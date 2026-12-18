package app.frameline;

import app.frameline.service.Mailer;
import java.util.ArrayList;
import java.util.List;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

/** Test stand-in for the real mailer: keeps every message so tests can read the emailed code. */
@Component
@Primary
public class RecordingMailer extends Mailer {
    public record Sent(String to, String subject, String body) {}

    public final List<Sent> sent = new ArrayList<>();

    public RecordingMailer() {
        super(null, "");
    }

    @Override
    public void send(String to, String subject, String body) {
        sent.add(new Sent(to, subject, body));
    }

    public String lastCodeFor(String to) {
        for (int i = sent.size() - 1; i >= 0; i--) {
            if (sent.get(i).to().equalsIgnoreCase(to)) {
                var m = java.util.regex.Pattern.compile("code is (\\d{6})").matcher(sent.get(i).body());
                if (m.find()) return m.group(1);
            }
        }
        return null;
    }
}
