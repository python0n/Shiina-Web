package dev.osunolimits.routes.api.get.auth;

import dev.osunolimits.utils.Visibility;
import java.sql.ResultSet;

import dev.osunolimits.api.RelationshipAction;
import dev.osunolimits.main.App;
import dev.osunolimits.modules.Shiina;
import dev.osunolimits.modules.ShiinaRoute;
import dev.osunolimits.modules.ShiinaRoute.ShiinaRequest;
import dev.osunolimits.utils.Validation;
import spark.Request;
import spark.Response;

public class HandleRelationship extends Shiina {

    private final String SEARCH_QUERY = "SELECT 1 FROM `relationships` WHERE `user1` = ? AND `user2` = ? AND `type` = ?";

    private final String kind;

    /** Each call adds or removes it. @param kind "friend" or "block" */
    public HandleRelationship(String kind) {
        this.kind = kind;
    }

    @Override
    public Object handle(Request req, Response res) throws Exception {
        ShiinaRequest shiina = new ShiinaRoute().handle(req, res);

        if(shiina.user == null) {
            return notFound(res, shiina);
        }
        // restricted players can still play, but not change their profile or interact with others
        if (Visibility.isRestricted(shiina.user.priv)) {
            return notFound(res, shiina);
        }

        int user1 = shiina.user.id;
        int user2 = 0;
        if (req.queryParams("u") != null && Validation.isNumeric(req.queryParams("u"))) {
            user2 = Integer.parseInt(req.queryParams("u"));
        }

        if(App.appCache.get("shiina:user:" + user2) == null) {
            return raw(res, shiina, "invalid user");
        }
        
        // the bot is everyone's friend
        if (user1 == user2 || user2 < 3) {
            return raw(res, shiina, "invalid user");
        }

        ResultSet searchResult = shiina.mysql.Query(SEARCH_QUERY, user1, user2, kind);
        boolean add = !searchResult.next();
        if (!RelationshipAction.change(user1, user2, kind, add)) {
            res.status(502);
            return raw(res, shiina, "error");
        }
        return raw(res, shiina, "");
    }
}
