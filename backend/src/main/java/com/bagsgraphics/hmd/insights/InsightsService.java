package com.bagsgraphics.hmd.insights;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bagsgraphics.hmd.common.ApiException;
import com.bagsgraphics.hmd.people.PeopleService;

/**
 * R6 summary figures. Read-only SQL over the ticket, triage and booking tables: a documented exception to
 * module encapsulation, for reporting only (docs/modules/insights.md).
 */
@Service
public class InsightsService {

    private final JdbcTemplate jdbc;
    private final PeopleService people;

    public InsightsService(JdbcTemplate jdbc, PeopleService people) {
        this.jdbc = jdbc;
        this.people = people;
    }

    public record RepeatRoom(String hostel, String block, String roomNo, long tickets) {}

    public record Report(Instant from, Instant to, long reported, long closed, long overdueNow,
                         Map<String, Long> openByPriority, Map<String, Long> byCategory,
                         Double avgHoursToBook, Double avgHoursToFix, Double avgRating, Double aiAgreementRate,
                         List<RepeatRoom> repeatRooms) {}

    @Transactional(readOnly = true)
    public Report report(Instant from, Instant to, UUID hostelId) {
        if (!from.isBefore(to)) {
            throw ApiException.badRequest("bad_range", "'from' must be before 'to'.");
        }
        Optional<Set<UUID>> scope = people.managedHostelIdsOfCurrentUser();
        if (hostelId != null && scope.isPresent() && !scope.get().contains(hostelId)) {
            throw ApiException.forbidden("You do not manage this hostel.");
        }
        // Build the hostel filter: one hostel, the manager's hostels, or (admin) everything.
        UUID[] hostels = hostelId != null ? new UUID[] {hostelId}
                : scope.map(s -> s.toArray(new UUID[0])).orElse(null);
        String where = hostels == null ? "true" : "r.hostel_id = any(?)";
        Timestamp f = Timestamp.from(from), t = Timestamp.from(to);

        long reported = count("select count(*) from tickets k join rooms r on r.id = k.room_id where " + where
                + " and k.created_at >= ? and k.created_at < ?", hostels, f, t);
        long closed = count("select count(*) from tickets k join rooms r on r.id = k.room_id where " + where
                + " and k.status = 'CLOSED' and k.closed_at >= ? and k.closed_at < ?", hostels, f, t);
        long overdue = count("select count(*) from tickets k join rooms r on r.id = k.room_id where " + where
                + " and k.status in ('OPEN','BOOKED','ON_THE_WAY','IN_PROGRESS') and k.due_at < now()", hostels);

        Map<String, Long> open = new LinkedHashMap<>();
        for (String p : List.of("UNSORTED", "EMERGENCY", "HIGH", "MEDIUM", "LOW")) open.put(p, 0L);
        query("select coalesce(k.priority, 'UNSORTED'), count(*) from tickets k join rooms r on r.id = k.room_id where " + where
                + " and k.status in ('OPEN','BOOKED','ON_THE_WAY','IN_PROGRESS') group by 1", hostels,
                rs -> open.put(rs.getString(1), rs.getLong(2)));

        Map<String, Long> byCategory = new LinkedHashMap<>();
        query("select coalesce(c.name, 'Not sorted yet'), count(*) from tickets k join rooms r on r.id = k.room_id"
                + " left join categories c on c.id = k.category_id where " + where
                + " and k.created_at >= ? and k.created_at < ? group by 1 order by 2 desc", hostels,
                rs -> byCategory.put(rs.getString(1), rs.getLong(2)), f, t);

        Double toBook = avg("""
                select avg(extract(epoch from (l.first_at - k.created_at)) / 3600) from tickets k join rooms r on r.id = k.room_id
                join (select ticket_id, min(at) first_at from ticket_status_log where to_status = 'BOOKED' group by ticket_id) l
                  on l.ticket_id = k.id where """ + " " + where + " and k.created_at >= ? and k.created_at < ?", hostels, f, t);
        Double toFix = avg("""
                select avg(extract(epoch from (l.first_at - k.created_at)) / 3600) from tickets k join rooms r on r.id = k.room_id
                join (select ticket_id, min(at) first_at from ticket_status_log where to_status = 'FIXED' group by ticket_id) l
                  on l.ticket_id = k.id where """ + " " + where + " and k.created_at >= ? and k.created_at < ?", hostels, f, t);
        Double rating = avg("select avg(k.rating) from tickets k join rooms r on r.id = k.room_id where " + where
                + " and k.rating is not null and k.closed_at >= ? and k.closed_at < ?", hostels, f, t);
        Double agreement = avg("""
                select avg(case when g.suggested_category_id = g.final_category_id and g.suggested_priority = g.final_priority then 1.0 else 0.0 end)
                from triage g join tickets k on k.id = g.ticket_id join rooms r on r.id = k.room_id
                where g.source = 'AI' and g.confirmed_at is not null and """ + " " + where + " and g.confirmed_at >= ? and g.confirmed_at < ?",
                hostels, f, t);

        List<RepeatRoom> repeats = new ArrayList<>();
        query("""
                select h.name, r.block, r.room_no, count(*) from tickets k join rooms r on r.id = k.room_id join hostels h on h.id = r.hostel_id
                where """ + " " + where + """
                 and k.created_at >= now() - interval '90 days' and k.status <> 'CANCELLED'
                group by h.name, r.block, r.room_no having count(*) >= 3 order by 4 desc limit 20""", hostels,
                rs -> repeats.add(new RepeatRoom(rs.getString(1), rs.getString(2), rs.getString(3), rs.getLong(4))));

        return new Report(from, to, reported, closed, overdue, open, byCategory, round(toBook), round(toFix), round(rating),
                agreement == null ? null : Math.round(agreement * 1000) / 1000.0, repeats);
    }

    private static Object[] args(UUID[] hostels, Object... rest) {
        List<Object> out = new ArrayList<>();
        if (hostels != null) out.add(hostels);
        out.addAll(List.of(rest));
        return out.toArray();
    }

    private long count(String sql, UUID[] hostels, Object... rest) {
        Long n = jdbc.queryForObject(sql, Long.class, args(hostels, rest));
        return n == null ? 0 : n;
    }

    private Double avg(String sql, UUID[] hostels, Object... rest) {
        return jdbc.queryForObject(sql, Double.class, args(hostels, rest));
    }

    private void query(String sql, UUID[] hostels, org.springframework.jdbc.core.RowCallbackHandler h, Object... rest) {
        jdbc.query(sql, h, args(hostels, rest));
    }

    private static Double round(Double d) {
        return d == null ? null : Math.round(d * 10) / 10.0;
    }
}
