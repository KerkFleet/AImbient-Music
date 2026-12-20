package com.kerkfleet.aimbientmusic.configuration;

import java.util.ArrayList;
import java.util.List;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;

/**
 * Captures log4j output for one logger during a test.
 */
public final class LogCapture extends AbstractAppender implements AutoCloseable {

    private final Logger logger;
    private final Level previous;
    private final List<String> messages = new ArrayList<>();

    private LogCapture(Logger logger) {
        super("aimbient-test-capture", null, null, true, Property.EMPTY_ARRAY);
        this.logger = logger;
        this.previous = logger.getLevel();
        start();
        logger.addAppender(this);
        logger.setLevel(Level.DEBUG);
    }

    public static LogCapture attach(Class<?> type) {
        return new LogCapture((Logger) LogManager.getLogger(type));
    }

    public synchronized List<String> messages() {
        return List.copyOf(messages);
    }

    public synchronized String joined() {
        return String.join("\n", messages);
    }

    public synchronized long warnCount() {
        return messages.stream().filter(line -> line.startsWith("WARN:")).count();
    }

    @Override
    public synchronized void append(LogEvent event) {
        messages.add(event.getLevel() + ":" + event.getMessage().getFormattedMessage());
    }

    @Override
    public void close() {
        logger.removeAppender(this);
        logger.setLevel(previous);
        stop();
    }
}
