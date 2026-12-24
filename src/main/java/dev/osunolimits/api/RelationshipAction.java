package dev.osunolimits.api;

import java.util.concurrent.TimeUnit;

import dev.osunolimits.common.APIRequest;
import dev.osunolimits.main.App;
import okhttp3.OkHttpClient;
import okhttp3.RequestBody;

/** Friends and blocks go through bancho, so they also count for a player who is in the game right now. */
public final class RelationshipAction {

    private static final OkHttpClient CLIENT = new OkHttpClient.Builder().callTimeout(10, TimeUnit.SECONDS).build();

    private RelationshipAction() {}

    /** @param kind "friend" or "block" */
    public static boolean change(int userId, int otherId, String kind, boolean add) {
        var request = APIRequest.build("/v1/relationship?id=" + userId + "&other=" + otherId + "&kind=" + kind + "&add=" + add)
                .newBuilder().post(RequestBody.create(new byte[0])).build();
        try (var answer = CLIENT.newCall(request).execute()) {
            return answer.isSuccessful();
        } catch (Exception e) {
            App.log.error("Failed to change a relationship", e);
            return false;
        }
    }
}
