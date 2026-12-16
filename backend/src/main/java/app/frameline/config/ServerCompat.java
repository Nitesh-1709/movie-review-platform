package app.frameline.config;

import java.nio.channels.Selector;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.web.embedded.tomcat.TomcatServletWebServerFactory;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.stereotype.Component;

/**
 * Some Windows machines (certain security suites / network filter drivers) refuse the loopback connection that
 * Java's NIO Selector needs, so Tomcat's default connector cannot start ("Unable to establish loopback connection").
 * When that is detected the server switches to Tomcat's NIO2 connector, which does not use a Selector.
 */
@Component
public class ServerCompat implements WebServerFactoryCustomizer<TomcatServletWebServerFactory> {
    private static final Logger log = LoggerFactory.getLogger(ServerCompat.class);

    @Override
    public void customize(TomcatServletWebServerFactory factory) {
        try (Selector s = Selector.open()) {
            s.wakeup();
        } catch (Exception e) {
            log.warn("Java NIO selector is unavailable on this machine ({}); using Tomcat NIO2 connector instead", e.getMessage());
            factory.setProtocol("org.apache.coyote.http11.Http11Nio2Protocol");
        }
    }
}
