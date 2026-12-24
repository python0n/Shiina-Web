package dev.osunolimits.routes.get.redirect;

import dev.osunolimits.modules.Shiina;
import dev.osunolimits.modules.ShiinaDocs;
import dev.osunolimits.modules.ShiinaRoute;
import dev.osunolimits.modules.ShiinaRoute.ShiinaRequest;

/** Addresses of osu.ppy.sh that people type or the game opens, for pages that are called something else here. */
public class ClientRedirect extends Shiina {

    private final String target;

    /** @param target where to go, :id is taken from the address, an ending with a star is a document */
    public ClientRedirect(String target) {
        this.target = target;
    }

    @Override
    public Object handle(spark.Request req, spark.Response res) throws Exception {
        ShiinaRequest shiina = new ShiinaRoute().handle(req, res);
        if (target.endsWith("/*")) {
            // the wiki in the game: its pages are the documents of the website
            String page = req.splat().length > 0 ? req.splat()[0].replaceAll("/+$", "") : "";
            return redirect(res, shiina, target.substring(0, target.length() - 1) + (ShiinaDocs.exists(page) ? page : "info"));
        }
        String id = req.params("id");
        if (target.contains(":id") && (id == null || !id.matches("[0-9]{1,9}"))) {
            return notFound(res, shiina);
        }
        return redirect(res, shiina, id == null ? target : target.replace(":id", id));
    }
}
