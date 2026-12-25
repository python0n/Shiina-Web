package dev.osunolimits.routes.get;

import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import dev.osunolimits.modules.Shiina;
import dev.osunolimits.modules.ShiinaRoute;
import dev.osunolimits.modules.ShiinaRoute.ShiinaRequest;
import dev.osunolimits.modules.training.SkillProfile;
import dev.osunolimits.modules.training.TrainingStore;
import spark.Request;
import spark.Response;

/** /training: what the replays of the logged in player say about their osu! skill. Nobody else can see it. */
public class Training extends Shiina {

    @Override
    public Object handle(Request req, Response res) throws Exception {
        ShiinaRequest shiina = new ShiinaRoute().handle(req, res);
        shiina.data.put("actNav", 0);
        if (!shiina.loggedIn) return redirect(res, shiina, "/login?path=/training");

        TrainingStore.request(shiina.user.id);
        int[] progress = TrainingStore.progress(shiina.mysql, shiina.user.id);
        shiina.data.put("done", progress[0]);
        shiina.data.put("all", progress[1]);
        List<SkillProfile.Play> plays = TrainingStore.plays(shiina.mysql, shiina.user.id);
        // while most of the plays are still being measured the numbers would only jump around
        if (progress[0] >= progress[1] * 0.95) {
            Map<String, Object> profile = SkillProfile.build(plays, TrainingStore.tries(shiina.mysql, shiina.user.id),
                    TrainingStore.others(shiina.mysql, shiina.user.id), System.currentTimeMillis() / 1000, ZoneId.systemDefault());
            if (profile != null) shiina.data.put("profile", profile);
        }
        return renderTemplate("training.html", shiina, res, req);
    }
}
