package app.frameline;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public abstract class ApiTestBase {
    static final String PW = "Passw0rd!";
    private static final AtomicInteger SEQ = new AtomicInteger();

    @Autowired protected MockMvc mvc;
    @Autowired protected ObjectMapper json;

    /** A browser-like client: keeps its own session cookie. */
    protected class Client {
        public MockHttpSession session = new MockHttpSession();
        public String username;

        public ResultActions send(String method, String url, Object body) throws Exception {
            var b = switch (method) {
                case "POST" -> org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(url);
                case "PUT" -> org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(url);
                case "DELETE" -> org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete(url);
                default -> org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(url);
            };
            b.session(session);
            if (!method.equals("GET")) b.with(csrf());
            if (body != null) b.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
            return mvc.perform(b);
        }

        public ResultActions get(String url) throws Exception { return send("GET", url, null); }
        public ResultActions post(String url, Object body) throws Exception { return send("POST", url, body); }
        public ResultActions put(String url, Object body) throws Exception { return send("PUT", url, body); }
        public ResultActions delete(String url) throws Exception { return send("DELETE", url, null); }

        public JsonNode body(ResultActions a) throws Exception {
            return json.readTree(a.andReturn().getResponse().getContentAsString());
        }

        public JsonNode getJson(String url) throws Exception { return body(get(url)); }
    }

    @Autowired protected app.frameline.data.UserRepository userRepo;
    @Autowired protected org.springframework.security.crypto.password.PasswordEncoder pwEncoder;

    protected Client admin() throws Exception {
        if (userRepo.findByUsernameIgnoreCase("testadmin").isEmpty()) {
            var u = new app.frameline.data.User();
            u.setUsername("testadmin");
            u.setEmail("testadmin@example.com");
            u.setDisplayName("Test Admin");
            u.setPasswordHash(pwEncoder.encode(PW));
            u.setSecurityQuestion("q");
            u.setSecurityAnswerHash(pwEncoder.encode("a"));
            u.setRole("ADMIN");
            userRepo.save(u);
        }
        return login("testadmin", PW);
    }

    protected Client anonymous() { return new Client(); }

    /** Registers a fresh unique user and returns a signed-in client. */
    protected Client newUser() throws Exception {
        Client c = new Client();
        String name = "user" + SEQ.incrementAndGet() + "x" + (System.nanoTime() % 100000);
        c.username = name;
        MvcResult r = c.post("/api/auth/register", Map.of("username", name, "email", name + "@example.com", "displayName", "User " + name,
                "password", PW, "securityQuestion", "Favourite colour?", "securityAnswer", "Blue")).andReturn();
        if (r.getResponse().getStatus() != 200) throw new IllegalStateException(r.getResponse().getContentAsString());
        c.session = (MockHttpSession) r.getRequest().getSession();
        return c;
    }

    protected Client login(String username, String password) throws Exception {
        Client c = new Client();
        MvcResult r = c.post("/api/auth/login", Map.of("username", username, "password", password)).andReturn();
        if (r.getResponse().getStatus() == 200) c.session = (MockHttpSession) r.getRequest().getSession();
        c.username = username;
        return c;
    }

    protected long filmId(String title) throws Exception {
        JsonNode page = json.readTree(mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/films").param("q", title))
                .andReturn().getResponse().getContentAsString());
        return page.get("items").get(0).get("id").asLong();
    }
}
