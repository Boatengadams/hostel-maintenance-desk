package com.bagsgraphics.hmd.user;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Every permission the system knows, with a human description for the roles screen.
 * A new system adds its own permissions here AND to the ADMIN role in a Flyway migration.
 */
public final class Permissions {

    private Permissions() {}

    public static final String USERS_READ = "users:read";
    public static final String USERS_WRITE = "users:write";
    public static final String ROLES_READ = "roles:read";
    public static final String ROLES_WRITE = "roles:write";
    public static final String AUDIT_READ = "audit:read";
    public static final String FILES_MANAGE_ALL = "files:manage-all";
    public static final String AI_READ = "ai:read";

    public static final Map<String, String> ALL;

    static {
        Map<String, String> m = new LinkedHashMap<>();
        m.put(USERS_READ, "See the list of users");
        m.put(USERS_WRITE, "Create, edit and disable users");
        m.put(ROLES_READ, "See roles and their permissions");
        m.put(ROLES_WRITE, "Create and edit roles");
        m.put(AUDIT_READ, "Read the audit log");
        m.put(FILES_MANAGE_ALL, "Open and delete any user's files");
        m.put(AI_READ, "See AI status and the AI suggestion log");
        ALL = java.util.Collections.unmodifiableMap(m);
    }

    public static boolean isKnown(String permission) {
        return ALL.containsKey(permission);
    }
}
