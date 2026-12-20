package com.kerkfleet.aimbientmusic.domain.exceptions;

/**
 * Exception thrown when configuration-related operations fail.
 * 
 * This exception is thrown when configuration files cannot be read,
 * configuration values are invalid, or configuration updates fail.
 * Part of the Domain Layer exceptions.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public class ConfigurationException extends RuntimeException {

    private final String configurationPath;
    private final Object invalidValue;

    /**
     * Creates a new ConfigurationException with a message.
     * 
     * @param message the exception message
     */
    public ConfigurationException(String message) {
        super(message);
        this.configurationPath = null;
        this.invalidValue = null;
    }

    /**
     * Creates a new ConfigurationException with a message and cause.
     * 
     * @param message the exception message
     * @param cause   the underlying cause
     */
    public ConfigurationException(String message, Throwable cause) {
        super(message, cause);
        this.configurationPath = null;
        this.invalidValue = null;
    }

    /**
     * Creates a new ConfigurationException for a specific configuration path.
     * 
     * @param message           the exception message
     * @param configurationPath the configuration path that caused the error
     */
    public ConfigurationException(String message, String configurationPath) {
        super(message);
        this.configurationPath = configurationPath;
        this.invalidValue = null;
    }

    /**
     * Creates a new ConfigurationException for a specific configuration path and
     * value.
     * 
     * @param message           the exception message
     * @param configurationPath the configuration path that caused the error
     * @param invalidValue      the invalid value that was attempted
     */
    public ConfigurationException(String message, String configurationPath, Object invalidValue) {
        super(message);
        this.configurationPath = configurationPath;
        this.invalidValue = invalidValue;
    }

    /**
     * Creates a new ConfigurationException with full details.
     * 
     * @param message           the exception message
     * @param cause             the underlying cause
     * @param configurationPath the configuration path that caused the error
     * @param invalidValue      the invalid value that was attempted
     */
    public ConfigurationException(String message, Throwable cause, String configurationPath, Object invalidValue) {
        super(message, cause);
        this.configurationPath = configurationPath;
        this.invalidValue = invalidValue;
    }

    /**
     * Gets the configuration path that caused this exception.
     * 
     * @return the configuration path, or null if not specified
     */
    public String getConfigurationPath() {
        return configurationPath;
    }

    /**
     * Gets the invalid value that caused this exception.
     * 
     * @return the invalid value, or null if not specified
     */
    public Object getInvalidValue() {
        return invalidValue;
    }

    /**
     * Checks if this exception includes configuration path information.
     * 
     * @return true if configuration path is available, false otherwise
     */
    public boolean hasConfigurationPath() {
        return configurationPath != null && !configurationPath.trim().isEmpty();
    }

    /**
     * Checks if this exception includes invalid value information.
     * 
     * @return true if invalid value is available, false otherwise
     */
    public boolean hasInvalidValue() {
        return invalidValue != null;
    }

    @Override
    public String getMessage() {
        StringBuilder message = new StringBuilder(super.getMessage());

        if (hasConfigurationPath()) {
            message.append(" [path: ").append(configurationPath).append("]");
        }

        if (hasInvalidValue()) {
            message.append(" [invalid value: ").append(invalidValue).append("]");
        }

        return message.toString();
    }
}
