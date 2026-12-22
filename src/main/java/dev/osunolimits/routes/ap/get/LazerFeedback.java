package dev.osunolimits.routes.ap.get;

import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.osunolimits.modules.Shiina;
import dev.osunolimits.modules.ShiinaRoute;
import dev.osunolimits.modules.ShiinaRoute.ShiinaRequest;
import dev.osunolimits.utils.osu.PermissionHelper;
import spark.Request;
import spark.Response;

/**
 * What the lazer client sends to the staff: errors of the game (table lazer_errors, the same
 * error is one row however often it happens) and reports of players (lazer_reports).
 */
public class LazerFeedback extends Shiina {

    private static final int PAGE_SIZE = 50;

    @Override
    public Object handle(Request req, Response res) throws Exception {
        ShiinaRequest shiina = new ShiinaRoute().handle(req, res);
        shiina.data.put("actNav", 25);

        if (!shiina.loggedIn) {
            res.redirect("/login");
            return notFound(res, shiina);
        }
        if (!PermissionHelper.hasPrivileges(shiina.user.priv, PermissionHelper.Privileges.MODERATOR)) {
            res.redirect("/");
            return notFound(res, shiina);
        }

        String tab = "reports".equals(req.queryParams("tab")) ? "reports" : "errors";
        String state = req.queryParamOrDefault("state", "open");
        if (!state.matches(tab.equals("errors") ? "open|fixed|ignored|all" : "open|reviewed|all")) state = "open";
        String pageParam = req.queryParamOrDefault("page", "0");
        int page = pageParam.matches("\\d{1,6}") ? Integer.parseInt(pageParam) : 0;

        List<Map<String, Object>> rows = tab.equals("errors") ? errors(shiina, state, page) : reports(shiina, state, page);
        boolean hasNextPage = rows.size() > PAGE_SIZE;
        if (hasNextPage) rows.remove(PAGE_SIZE);

        shiina.data.put("openErrors", count(shiina, "SELECT COUNT(*) AS c FROM lazer_errors WHERE state = 'open'"));
        shiina.data.put("openReports", count(shiina, "SELECT COUNT(*) AS c FROM lazer_reports WHERE reviewed_at IS NULL"));
        shiina.data.put("tab", tab);
        shiina.data.put("state", state);
        shiina.data.put("page", page);
        shiina.data.put("rows", rows);
        shiina.data.put("hasNextPage", hasNextPage);
        return renderTemplate("ap/lazer.html", shiina, res, req);
    }

    private static int count(ShiinaRequest shiina, String sql) throws Exception {
        ResultSet rs = shiina.mysql.Query(sql);
        return rs != null && rs.next() ? rs.getInt("c") : 0;
    }

    private static List<Map<String, Object>> errors(ShiinaRequest shiina, String state, int page) throws Exception {
        List<Object> params = new ArrayList<>();
        if (!state.equals("all")) params.add(state);
        params.add(PAGE_SIZE + 1);
        params.add(page * PAGE_SIZE);
        return read(shiina.mysql.Query(
                "SELECT e.id, e.type, e.message, e.stack, e.context, e.first_version, e.version, e.`system`, e.crash, "
                + "e.occurrences, e.first_seen, e.last_seen, e.state, e.note, e.last_user AS user_id, u.name AS username, "
                + "rv.name AS reviewer, (SELECT COUNT(*) FROM lazer_error_users x WHERE x.error_id = e.id) AS players "
                + "FROM lazer_errors e LEFT JOIN users u ON u.id = e.last_user LEFT JOIN users rv ON rv.id = e.reviewed_by"
                + (state.equals("all") ? "" : " WHERE e.state = ?") + " ORDER BY e.last_seen DESC, e.id DESC LIMIT ? OFFSET ?",
                params.toArray()));
    }

    private static List<Map<String, Object>> reports(ShiinaRequest shiina, String state, int page) throws Exception {
        String where = state.equals("open") ? " WHERE r.reviewed_at IS NULL"
                : state.equals("reviewed") ? " WHERE r.reviewed_at IS NOT NULL" : "";
        return read(shiina.mysql.Query(
                "SELECT r.id, r.reporter, a.name AS reporter_name, r.reported, b.name AS reported_name, r.target_type, "
                + "r.target_text, r.reason, r.comment, r.created_at, r.reviewed_at, r.note, rv.name AS reviewer "
                + "FROM lazer_reports r LEFT JOIN users a ON a.id = r.reporter LEFT JOIN users b ON b.id = r.reported "
                + "LEFT JOIN users rv ON rv.id = r.reviewed_by" + where + " ORDER BY r.id DESC LIMIT ? OFFSET ?",
                PAGE_SIZE + 1, page * PAGE_SIZE));
    }

    /** Every column by its name; no nulls, the template would stop on them. */
    private static List<Map<String, Object>> read(ResultSet rs) throws Exception {
        List<Map<String, Object>> rows = new ArrayList<>();
        while (rs != null && rs.next()) {
            Map<String, Object> row = new LinkedHashMap<>();
            var meta = rs.getMetaData();
            for (int i = 1; i <= meta.getColumnCount(); i++) {
                String name = meta.getColumnLabel(i);
                boolean number = name.matches("id|user_id|reporter|reported|occurrences|players|crash");
                row.put(name, number ? (Object) rs.getInt(i) : rs.getString(i) == null ? "" : rs.getString(i));
            }
            // comments written on the website are saved escaped, the template escapes everything again
            row.computeIfPresent("target_text", (k, v) -> v.toString().replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&"));
            rows.add(row);
        }
        return rows;
    }
}
