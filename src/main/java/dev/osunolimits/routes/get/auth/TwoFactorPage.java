package dev.osunolimits.routes.get.auth;

import java.sql.ResultSet;
import java.util.List;
import java.util.Map;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;

import dev.osunolimits.main.App;
import dev.osunolimits.modules.Shiina;
import dev.osunolimits.modules.ShiinaRoute;
import dev.osunolimits.modules.ShiinaRoute.ShiinaRequest;
import dev.osunolimits.modules.utils.SEOBuilder;
import dev.osunolimits.modules.utils.SecurityEvents;
import dev.osunolimits.modules.utils.TwoFactor;
import dev.osunolimits.utils.Auth;
import spark.Request;
import spark.Response;

/** /2fa: setting up codes from a phone, typing one before the admin panel, and turning them off. */
public class TwoFactorPage extends Shiina {

    public enum Action {
        SHOW, SETUP, CODE, OFF
    }

    private final Action action;

    public TwoFactorPage(Action action) {
        this.action = action;
    }

    @Override
    public Object handle(Request req, Response res) throws Exception {
        ShiinaRequest shiina = new ShiinaRoute().handle(req, res);
        shiina.data.put("actNav", 0);
        res.header("Cache-Control", "no-store");

        String path = TwoFactor.safePath(req.queryParams("path"));
        if (!shiina.loggedIn) {
            return redirect(res, shiina, "/login?path=/2fa");
        }
        if (!TwoFactor.on() || !TwoFactor.allowed(shiina.user.priv)) {
            return redirect(res, shiina, "/");
        }

        int userId = shiina.user.id;
        String token = req.cookie("shiina");
        boolean enrolled = TwoFactor.find(shiina.mysql, userId) != null;
        boolean blocked = TwoFactor.blocked(userId);
        String error = null;

        if (action == Action.SHOW) {
            if (blocked) {
                error = "Too many wrong codes, try again in 15 minutes";
            }
        } else if (blocked) {
            error = "Too many wrong codes, try again in 15 minutes";
        } else if (action == Action.SETUP && !enrolled) {
            // the password too, so an open browser is not enough to put somebody else's phone here
            if (!passwordMatches(shiina, req.queryParams("password"))) {
                error = "Wrong password";
            } else {
                List<String> codes = TwoFactor.enroll(shiina.mysql, userId, req.queryParams("code"));
                if (codes == null) {
                    error = "Wrong code";
                } else {
                    TwoFactor.pass(token, userId);
                    tell(shiina, "two-factor login turned on");
                    shiina.data.put("recovery", codes);
                    return show(shiina, res, req, "done", path);
                }
            }
        } else if (action == Action.CODE && enrolled) {
            if (TwoFactor.verify(shiina.mysql, userId, req.queryParams("code"))) {
                TwoFactor.pass(token, userId);
                return redirect(res, shiina, path);
            }
            error = "Wrong code";
        } else if (action == Action.OFF && enrolled) {
            if (TwoFactor.verify(shiina.mysql, userId, req.queryParams("code"))) {
                TwoFactor.turnOff(shiina.mysql, userId);
                tell(shiina, "two-factor login turned off");
                return redirect(res, shiina, "/2fa");
            }
            error = "Wrong code";
        }

        if (error != null) {
            if (!blocked && TwoFactor.fail(userId)) {
                tell(shiina, "too many wrong two-factor codes");
            }
            shiina.data.put("error", error);
        }

        if (!enrolled) {
            String secret = TwoFactor.setupSecret(userId);
            String link = TwoFactor.otpauth(String.valueOf(App.customization.get("serverName")), shiina.user.name, secret);
            shiina.data.put("secret", secret.replaceAll("(.{4})(?!$)", "$1 "));
            shiina.data.put("link", link);
            shiina.data.put("qr", qr(link));
            return show(shiina, res, req, "setup", path);
        }
        if (TwoFactor.passed(token, userId)) {
            shiina.data.put("recoveryLeft", TwoFactor.find(shiina.mysql, userId).recovery().size());
            return show(shiina, res, req, "on", path);
        }
        return show(shiina, res, req, "code", path);
    }

    private Object show(ShiinaRequest shiina, Response res, Request req, String step, String path) {
        shiina.data.put("step", step);
        shiina.data.put("path", path);
        shiina.data.put("seo", new SEOBuilder("2FA", String.valueOf(App.customization.get("homeDescription"))));
        return renderTemplate("two_factor.html", shiina, res, req);
    }

    private static void tell(ShiinaRequest shiina, String what) {
        SecurityEvents.publish(shiina.mysql, "staff_action", shiina.user.id, shiina.user.id, what);
    }

    private static boolean passwordMatches(ShiinaRequest shiina, String password) throws Exception {
        if (password == null || password.isEmpty()) {
            return false;
        }
        ResultSet rs = shiina.mysql.Query("SELECT `pw_bcrypt` FROM `users` WHERE `id` = ?", shiina.user.id);
        return rs != null && rs.next() && Auth.checkPwLazy(password, rs.getString("pw_bcrypt")).matched;
    }

    /** The QR code as one path of an SVG, drawn here so the secret goes to no other service. */
    static String qr(String text) throws WriterException {
        BitMatrix bits = new QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0,
                Map.of(EncodeHintType.MARGIN, 3, EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M));
        StringBuilder path = new StringBuilder();
        for (int y = 0; y < bits.getHeight(); y++) {
            for (int x = 0; x < bits.getWidth(); x++) {
                if (bits.get(x, y)) {
                    path.append('M').append(x).append(' ').append(y).append("h1v1h-1z");
                }
            }
        }
        return "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 " + bits.getWidth() + " " + bits.getHeight()
                + "\" width=\"220\" height=\"220\" role=\"img\" aria-label=\"QR\" shape-rendering=\"crispEdges\">"
                + "<rect width=\"100%\" height=\"100%\" fill=\"#fff\"/><path d=\"" + path + "\" fill=\"#000\"/></svg>";
    }
}
