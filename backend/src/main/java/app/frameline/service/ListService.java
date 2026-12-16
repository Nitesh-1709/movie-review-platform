package app.frameline.service;

import app.frameline.data.*;
import app.frameline.dto.Dto.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ListService {
    private final ReadModel rm;
    private final FilmListRepository lists;
    private final ListItemRepository items;
    private final ListLikeRepository likes;
    private final FilmRepository films;

    public ListService(ReadModel rm, FilmListRepository lists, ListItemRepository items, ListLikeRepository likes, FilmRepository films) {
        this.rm = rm;
        this.lists = lists;
        this.items = items;
        this.likes = likes;
        this.films = films;
    }

    private static final String SUMMARY = """
            select l.id, l.user_id, u.username, u.display_name, l.title, l.description, l.ranked, l.created_at,
                   (select count(*) from list_items i where i.list_id = l.id) as n,
                   (select count(*) from list_likes k where k.list_id = l.id) as likes,
                   (select count(*) from list_likes k where k.list_id = l.id and k.user_id = ?) as liked_me
            from film_lists l join users u on u.id = l.user_id """;

    public List<ListSummary> summaries(long viewer, String tail, Object... args) {
        Object[] all = new Object[args.length + 1];
        all[0] = viewer;
        System.arraycopy(args, 0, all, 1, args.length);
        List<ListSummary> raw = rm.jdbc.query(SUMMARY + " " + tail, (rs, i) -> new ListSummary(rs.getLong(1), rs.getLong(2), rs.getString(3),
                rs.getString(4), rs.getString(5), rs.getString(6), rs.getBoolean(7), rs.getInt(9), rs.getInt(10), rs.getInt(11) > 0,
                List.of(), rs.getTimestamp(8).toLocalDateTime()), all);
        List<ListSummary> out = new ArrayList<>();
        for (ListSummary s : raw) {
            List<Long> ids = rm.jdbc.queryForList("select film_id from list_items where list_id = ? order by sort_order limit 5", Long.class, s.id());
            out.add(new ListSummary(s.id(), s.userId(), s.username(), s.displayName(), s.title(), s.description(), s.ranked(),
                    s.filmCount(), s.likes(), s.likedByMe(), rm.filmsByIds(ids, viewer), s.createdAt()));
        }
        return out;
    }

    public List<ListSummary> popular(long viewer) {
        return summaries(viewer, "order by likes desc, l.created_at desc limit 30");
    }

    public List<ListSummary> forUser(String username, long viewer) {
        return summaries(viewer, "where l.user_id = ? order by l.created_at desc", rm.userIdByUsername(username));
    }

    public ListDetail detail(long id, long viewer) {
        List<ListSummary> s = summaries(viewer, "where l.id = ?", id);
        if (s.isEmpty()) throw ApiException.notFound("List");
        List<ListItem> li = items.findByListIdOrderBySortOrderAsc(id);
        Map<Long, FilmView> fv = new HashMap<>();
        rm.filmsByIds(li.stream().map(ListItem::getFilmId).toList(), viewer).forEach(f -> fv.put(f.id(), f));
        List<ListItemView> out = new ArrayList<>();
        int pos = 1;
        for (ListItem i : li) out.add(new ListItemView(pos++, i.getNote(), fv.get(i.getFilmId())));
        return new ListDetail(s.get(0), out);
    }

    @Transactional
    public ListDetail create(long userId, ListReq r) {
        FilmList l = new FilmList();
        l.setUserId(userId);
        l.setTitle(r.title().trim());
        l.setDescription(r.description() == null || r.description().isBlank() ? null : r.description().trim());
        l.setRanked(r.ranked());
        lists.save(l);
        if (r.filmIds() != null) {
            int pos = 1;
            for (Long fid : new LinkedHashSet<>(r.filmIds())) {
                if (!films.existsById(fid)) throw ApiException.notFound("Film");
                addItem(l.getId(), fid, null, pos++);
            }
        }
        return detail(l.getId(), userId);
    }

    private FilmList owned(long userId, boolean admin, long listId) {
        FilmList l = lists.findById(listId).orElseThrow(() -> ApiException.notFound("List"));
        if (l.getUserId() != userId && !admin) throw ApiException.forbidden("This is not your list");
        return l;
    }

    @Transactional
    public ListDetail update(long userId, long id, ListReq r) {
        FilmList l = owned(userId, false, id);
        l.setTitle(r.title().trim());
        l.setDescription(r.description() == null || r.description().isBlank() ? null : r.description().trim());
        l.setRanked(r.ranked());
        lists.save(l);
        return detail(id, userId);
    }

    @Transactional
    public void delete(long userId, boolean admin, long id) {
        lists.delete(owned(userId, admin, id));
    }

    private void addItem(long listId, long filmId, String note, int pos) {
        ListItem i = new ListItem();
        i.setListId(listId);
        i.setFilmId(filmId);
        i.setSortOrder(pos);
        i.setNote(note == null || note.isBlank() ? null : note.trim());
        items.save(i);
    }

    @Transactional
    public ListDetail add(long userId, long listId, ListItemReq r) {
        owned(userId, false, listId);
        if (!films.existsById(r.filmId())) throw ApiException.notFound("Film");
        if (items.findByListIdAndFilmId(listId, r.filmId()).isEmpty()) {
            addItem(listId, r.filmId(), r.note(), items.countByListId(listId) + 1);
        }
        return detail(listId, userId);
    }

    @Transactional
    public ListDetail remove(long userId, long listId, long filmId) {
        owned(userId, false, listId);
        items.findByListIdAndFilmId(listId, filmId).ifPresent(items::delete);
        renumber(listId, null);
        return detail(listId, userId);
    }

    @Transactional
    public ListDetail reorder(long userId, long listId, ReorderReq r) {
        owned(userId, false, listId);
        renumber(listId, r.filmIds());
        return detail(listId, userId);
    }

    private void renumber(long listId, List<Long> order) {
        List<ListItem> current = items.findByListIdOrderBySortOrderAsc(listId);
        Map<Long, ListItem> byFilm = new LinkedHashMap<>();
        current.forEach(i -> byFilm.put(i.getFilmId(), i));
        List<ListItem> sorted = new ArrayList<>();
        if (order != null) order.forEach(fid -> { ListItem i = byFilm.remove(fid); if (i != null) sorted.add(i); });
        sorted.addAll(byFilm.values());
        int pos = 1;
        for (ListItem i : sorted) {
            i.setSortOrder(pos++);
            items.save(i);
        }
    }

    @Transactional
    public ListDetail like(long userId, long listId, boolean like) {
        if (!lists.existsById(listId)) throw ApiException.notFound("List");
        var existing = likes.findByUserIdAndListId(userId, listId);
        if (like && existing.isEmpty()) {
            ListLike l = new ListLike();
            l.setUserId(userId);
            l.setListId(listId);
            likes.save(l);
        } else if (!like) {
            existing.ifPresent(likes::delete);
        }
        return detail(listId, userId);
    }
}
