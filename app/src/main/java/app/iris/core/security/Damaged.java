package app.iris.core.security;

import java.io.IOException;

/**
 * The bytes were read, but their content is wrong. Trying again cannot help. Other failures, such as
 * low storage or an unavailable key, stay ordinary exceptions because they may pass.
 */
public final class Damaged extends IOException {
    public Damaged(String message) {
        super(message);
    }
}
