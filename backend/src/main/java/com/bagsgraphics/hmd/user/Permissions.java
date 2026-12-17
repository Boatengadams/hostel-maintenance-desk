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

    // Hostel Maintenance Desk
    public static final String TICKETS_REPORT = "tickets:report";
    public static final String TICKETS_MANAGE = "tickets:manage";
    public static final String ARTISANS_MANAGE = "artisans:manage";
    public static final String INSIGHTS_READ = "insights:read";
    public static final String JOBS_WORK = "jobs:work";
    public static final String CATALOG_MANAGE = "catalog:manage";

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
        m.put(TICKETS_REPORT, "Report faults and track your own tickets");
        m.put(TICKETS_MANAGE, "Review, book and cancel tickets in your hostels");
        m.put(ARTISANS_MANAGE, "Add and edit artisans");
        m.put(INSIGHTS_READ, "See summary figures for your hostels");
        m.put(JOBS_WORK, "See and update your own jobs as an artisan");
        m.put(CATALOG_MANAGE, "Manage hostels, rooms, fault categories and overdue times");
        ALL = java.util.Collections.unmodifiableMap(m);
    }

    public static boolean isKnown(String permission) {
        return ALL.containsKey(permission);
    }
}
