package dev.osunolimits.main;

import java.sql.SQLException;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import dev.osunolimits.common.AppCache;
import dev.osunolimits.main.init.StartupDatabaseTask;
import dev.osunolimits.main.init.StartupOkHttpTask;
import dev.osunolimits.main.init.StartupSetupCronTask;
import dev.osunolimits.main.init.StartupSetupDataTask;
import dev.osunolimits.main.init.StartupSetupMarketTask;
import dev.osunolimits.main.init.StartupSetupRedisTask;
import dev.osunolimits.main.init.StartupTextTask;
import dev.osunolimits.main.init.StartupWebServerTask;
import dev.osunolimits.main.init.cfg.AutorunSQLTask;
import dev.osunolimits.main.init.cfg.RobotJsonConfigTask;
import dev.osunolimits.main.init.cfg.StartupInitCustomizations;
import dev.osunolimits.main.init.engine.StartupTaskRunner;
import dev.osunolimits.main.init.logger.StartupLogConfigTask;
import dev.osunolimits.main.init.logger.StartupLoggerLevelTask;
import dev.osunolimits.models.Action;
import dev.osunolimits.modules.ShiinaDocs;
import dev.osunolimits.modules.cron.CountryLeaderboardTask;
import dev.osunolimits.modules.cron.DatabaseCleanUpTask;
import dev.osunolimits.modules.cron.DonatorCleanUpTask;
import dev.osunolimits.modules.cron.MultiDetectionTask;
import dev.osunolimits.modules.cron.ServerStatsCollectorTask;
import dev.osunolimits.modules.cron.ShiinaRankCache;
import dev.osunolimits.modules.cron.engine.Cron;
import dev.osunolimits.modules.utils.GroupRegistry;
import dev.osunolimits.modules.utils.ShiinaAchievementsSorter;
import dev.osunolimits.modules.utils.ThemeLoader;
import dev.osunolimits.modules.utils.UserInfoCache;
import dev.osunolimits.plugins.PluginLoader;
import dev.osunolimits.plugins.ShiinaRegistry;
import dev.osunolimits.routes.videos.Videos;
import dev.osunolimits.routes.ap.api.PubSubHandler;
import dev.osunolimits.routes.ap.api.RecoverAccount;
import dev.osunolimits.routes.ap.get.Audit;
import dev.osunolimits.routes.ap.get.Bancho;
import dev.osunolimits.routes.ap.get.ChatExplorer;
import dev.osunolimits.routes.ap.get.Commands;
import dev.osunolimits.routes.ap.get.MapRanking;
import dev.osunolimits.routes.ap.get.MapRequests;
import dev.osunolimits.routes.ap.get.ModularSettings;
import dev.osunolimits.routes.ap.get.Multiaccounts;
import dev.osunolimits.routes.ap.get.AnticheatReports;
import dev.osunolimits.routes.ap.post.HandleAnticheatReview;
import dev.osunolimits.routes.ap.get.Start;
import dev.osunolimits.routes.ap.get.Themes;
import dev.osunolimits.routes.ap.get.groups.Groups;
import dev.osunolimits.routes.ap.get.groups.ManageGroup;
import dev.osunolimits.routes.ap.get.groups.ProcessGroup;
import dev.osunolimits.routes.ap.get.system.SystemConnections;
import dev.osunolimits.routes.ap.get.system.SystemCron;
import dev.osunolimits.routes.ap.get.system.SystemNav;
import dev.osunolimits.routes.ap.get.system.SystemPlugins;
import dev.osunolimits.routes.ap.get.system.SystemThreads;
import dev.osunolimits.routes.ap.get.system.SystemView;
import dev.osunolimits.routes.ap.get.users.ApUser;
import dev.osunolimits.routes.ap.get.users.Users;
import dev.osunolimits.routes.ap.post.ChangeSetting;
import dev.osunolimits.routes.ap.post.ChangeTheme;
import dev.osunolimits.routes.ap.post.DenyMapRequest;
import dev.osunolimits.routes.ap.post.HandleMapStatusUpdate;
import dev.osunolimits.routes.ap.post.ProcessManageGroup;
import dev.osunolimits.routes.api.get.GetComments;
import dev.osunolimits.routes.api.get.GetFirstPlaces;
import dev.osunolimits.routes.api.get.GetPlaycountGraph;
import dev.osunolimits.routes.api.get.GetPlayerScores;
import dev.osunolimits.routes.api.get.GetPpHistory;
import dev.osunolimits.routes.api.get.GetRankCache;
import dev.osunolimits.routes.api.get.Health;
import dev.osunolimits.routes.api.get.Search;
import dev.osunolimits.routes.api.get.auth.GetLastDayPlayerAdmin;
import dev.osunolimits.routes.api.get.auth.HandleBeatmapFavorite;
import dev.osunolimits.routes.api.get.auth.HandleClanAction;
import dev.osunolimits.routes.api.get.auth.HandleClanDisband;
import dev.osunolimits.routes.api.get.auth.HandleClanLeave;
import dev.osunolimits.routes.api.get.auth.HandleClanRequest;
import dev.osunolimits.routes.api.get.auth.HandleOnBoarding;
import dev.osunolimits.routes.api.get.auth.HandleRelationship;
import dev.osunolimits.routes.api.get.image.GetBanner;
import dev.osunolimits.routes.get.Beatmap;
import dev.osunolimits.routes.get.Beatmaps;
import dev.osunolimits.routes.get.Bot;
import dev.osunolimits.routes.get.Leaderboard;
import dev.osunolimits.routes.get.Hypo;
import dev.osunolimits.routes.get.Reworks;
import dev.osunolimits.routes.get.OnBoarding;
import dev.osunolimits.routes.get.User;
import dev.osunolimits.routes.get.UserScore;
import dev.osunolimits.routes.get.MultiplayerMatch;
import dev.osunolimits.routes.get.MatchView;
import dev.osunolimits.routes.get.Analyzer;
import dev.osunolimits.routes.get.Training;
import dev.osunolimits.routes.get.MatchList;
import dev.osunolimits.routes.get.auth.TwoFactorPage;
import dev.osunolimits.routes.get.auth.Login;
import dev.osunolimits.routes.get.auth.Register;
import dev.osunolimits.routes.get.clans.Clan;
import dev.osunolimits.routes.get.clans.Clans;
import dev.osunolimits.routes.get.clans.ManageClan;
import dev.osunolimits.routes.get.errors.NotFound;
import dev.osunolimits.routes.get.errors.InternalError;
import dev.osunolimits.routes.get.errors.Forbidden;
import dev.osunolimits.routes.get.modular.Home;
import dev.osunolimits.routes.get.modular.ModuleRegister;
import dev.osunolimits.routes.get.modular.ShiinaModule;
import dev.osunolimits.routes.get.modular.home.BigHeader;
import dev.osunolimits.routes.get.modular.home.MoreInfos;
import dev.osunolimits.routes.get.redirect.BeatmapSetRedirect;
import dev.osunolimits.routes.get.redirect.ClientRedirect;
import dev.osunolimits.routes.get.redirect.MpRedirect;
import dev.osunolimits.routes.get.settings.Authentication;
import dev.osunolimits.routes.get.settings.Customization;
import dev.osunolimits.routes.get.settings.Data;
import dev.osunolimits.routes.get.settings.Settings;
import dev.osunolimits.routes.get.simple.ForgotPassword;
import dev.osunolimits.routes.get.simple.Recover;
import dev.osunolimits.routes.get.user.Relations;
import dev.osunolimits.routes.post.HandleComment;
import dev.osunolimits.routes.post.HandleLogin;
import dev.osunolimits.routes.post.HandleLogout;
import dev.osunolimits.routes.post.HandleForgotPassword;
import dev.osunolimits.routes.post.HandleRecovery;
import dev.osunolimits.routes.post.HandleRegister;
import dev.osunolimits.routes.post.settings.auth.HandleTokenDeletion;
import dev.osunolimits.routes.post.settings.customization.HandleAvatarChange;
import dev.osunolimits.routes.post.settings.customization.HandleBannerChange;
import dev.osunolimits.routes.post.settings.customization.HandleClanCreation;
import dev.osunolimits.routes.post.settings.customization.HandleFlagChange;
import dev.osunolimits.routes.post.settings.customization.HandleGfxDeletion;
import dev.osunolimits.routes.post.settings.customization.HandleModeChange;
import dev.osunolimits.routes.post.settings.customization.HandleNameChange;
import dev.osunolimits.routes.post.settings.customization.HandleUserpageChange;
import dev.osunolimits.routes.post.settings.customization.HandleUserpagePreview;
import dev.osunolimits.routes.post.settings.data.HandleAccountDeletion;
import dev.osunolimits.routes.post.settings.data.HandleDataRequest;
import dev.osunolimits.utils.Auth;
import io.github.cdimascio.dotenv.Dotenv;
import okhttp3.OkHttpClient;
import redis.clients.jedis.JedisPooled;
import dev.osunolimits.routes.get.ReplayList;
import dev.osunolimits.routes.post.HandleReplaySubmit;
import dev.osunolimits.routes.ap.get.ApReplayList;
import dev.osunolimits.routes.ap.get.ApReplayDownload;
import dev.osunolimits.routes.ap.post.HandleReplayAction;
import dev.osunolimits.routes.ap.post.ToggleMatchHidden;

/**
 * shiina - a modern osu! private server frontend for the web
 * By Marc Andre Herpers
 */
public class App {

    public static final Logger log = LoggerFactory.getLogger("Shiina-Web");
    public static final OkHttpClient sharedClient = new OkHttpClient();
    public static final AppCache appCache = new AppCache();

    public static final String appSecret = Auth.generateNewToken();
    
    public static Dotenv loggerEnv;
    public static Dotenv env;
    public static Map<String, Object> customization;

    
    public static JedisPooled jedisPool;
    public static WebServer webServer;

    public static String version = "2.0.0branch";
    public static String dbVersion = "2.0.0";

    public static boolean devMode = false;

    public static Cron cron = new Cron();

    public static void main(String[] args) throws SQLException {
        if (args.length > 0 && args[0].equals("-dev")) {
            devMode = true;
            log.info("Running shiina in development mode, do not use this in production!");
            log.info("Also some stuff will not work when not running a prod instance in the bg!");
        }

        env = Dotenv.configure().ignoreIfMissing().systemProperties().directory(".config/").load();
        loggerEnv = Dotenv.configure().systemProperties().directory(".config/").filename("logger.env").load();
        
        StartupTaskRunner.register(new StartupTextTask());
        StartupTaskRunner.register(new StartupLoggerLevelTask());
        StartupTaskRunner.register(new StartupSetupDataTask());
        StartupTaskRunner.register(new StartupLogConfigTask());
        StartupTaskRunner.register(new StartupDatabaseTask());
        StartupTaskRunner.register(new StartupSetupRedisTask());
        StartupTaskRunner.register(new AutorunSQLTask());

        StartupTaskRunner.register(new StartupInitCustomizations());

        ThemeLoader.loadThemes();

        StartupTaskRunner.register(new StartupWebServerTask());
        StartupTaskRunner.register(new StartupOkHttpTask());

        StartupTaskRunner.register(new RobotJsonConfigTask());
        StartupTaskRunner.register(new StartupSetupCronTask());

        ModuleRegister.registerInternalModule("home", new BigHeader());
        ModuleRegister.registerInternalModule("home", ShiinaModule.fromRawHtml("HomeInfos", "infos", "home/infos.html"));
        ModuleRegister.registerInternalModule("home", new MoreInfos());

        StartupTaskRunner.register(new StartupSetupMarketTask());

        GroupRegistry.revalidate();

        UserInfoCache.populateIfNeeded();

        ShiinaDocs shiinaDocs = null;
        try {
            shiinaDocs = new ShiinaDocs();
        } catch (Exception e) {
            System.out.println("[WARN] ShiinaDocs disabled: " + e);
        }
shiinaDocs.initializeDocs();

        ShiinaAchievementsSorter.initialize();

        cron.registerTimedTask(120, new MultiDetectionTask());
        // anticheat checks of new replays, reports go to /ap/anticheat
        cron.registerTimedTask(1, new dev.osunolimits.modules.cron.ReplayAnticheatTask());
        cron.registerTimedTask(30, new DatabaseCleanUpTask());
        // replays uploaded in /ap/replaycheck are kept 30 days
        cron.registerTimedTask(60, new dev.osunolimits.modules.cron.ReplayCheckCleanupTask());
        cron.registerTimedTask(30, new CountryLeaderboardTask());
        cron.registerTimedTask(30, new DonatorCleanUpTask());
        cron.registerFixedRateTask(9, 59, new ShiinaRankCache());
        cron.registerTaskEach15Minutes(new ServerStatsCollectorTask());
        // signals to phones with the app, off without a Firebase key
        dev.osunolimits.modules.training.TrainingStore.answerTheGame();
        dev.osunolimits.modules.push.PushWatcher.start(env.get("FIREBASE_KEY_FILE"), env.get("STATUS_NOW_URL"));

        WebServer.get("/health", new Health());

        WebServer.get("/", new Home());
        WebServer.get("/lang/:code", dev.osunolimits.modules.utils.I18n::handleSwitch);
        WebServer.get("/beatmaps", new Beatmaps());
        WebServer.get("/leaderboard", new Leaderboard());
        WebServer.get("/hypo", new Hypo());
        WebServer.get("/reworks", new Reworks());
        WebServer.get("/pp", new dev.osunolimits.routes.get.PpCalc());
        WebServer.get("/wrapped", new dev.osunolimits.routes.get.Wrapped());
        WebServer.get("/wrapped/:year", new dev.osunolimits.routes.get.Wrapped());
        WebServer.get("/wrapped/:year/u/:id", new dev.osunolimits.routes.get.Wrapped());

        WebServer.get("/clans", new Clans());
        WebServer.get("/clan/:id", new Clan());
        WebServer.get("/clan/:id/settings", new ManageClan());
        WebServer.get("/scores/:id", new UserScore());
        WebServer.get("/b/:id", new Beatmap());
        WebServer.get("/u/1", new Bot());
        WebServer.get("/u/:id", new User());
        WebServer.get("/comments", new dev.osunolimits.routes.get.UserComments());
        WebServer.get("/users/:id", new dev.osunolimits.routes.get.redirect.UserRedirect());

        WebServer.get("/matches", new MatchList());
        WebServer.get("/chat", new dev.osunolimits.routes.get.Chat());
        WebServer.post("/api/v1/chat/ticket", new dev.osunolimits.routes.api.chat.ChatApi.Ticket());
        WebServer.get("/api/v1/chat/conversations", new dev.osunolimits.routes.api.chat.ChatApi.Conversations());
        WebServer.get("/api/v1/chat/history", new dev.osunolimits.routes.api.chat.ChatApi.History());
        WebServer.post("/api/v1/chat/read", new dev.osunolimits.routes.api.chat.ChatApi.Read());
        WebServer.get("/api/v1/chat/unread", new dev.osunolimits.routes.api.chat.ChatApi.Unread());
        WebServer.get("/api/v1/chat/channel", new dev.osunolimits.routes.api.chat.ChatApi.ChannelHistory());
        WebServer.get("/api/v1/chat/users", new dev.osunolimits.routes.api.chat.ChatApi.Users());
        WebServer.get("/api/v1/notifications", new dev.osunolimits.routes.api.chat.NotificationsApi.ListRoute());
        WebServer.post("/api/v1/notifications/read", new dev.osunolimits.routes.api.chat.NotificationsApi.ReadRoute());
        WebServer.post("/api/v1/app/device", new dev.osunolimits.routes.api.AppDeviceApi());
        WebServer.get("/analyzer", new Analyzer());
        WebServer.get("/analyzer/:score_id", new Analyzer());
        WebServer.get(Training.PATH, new Training());
        // the short address, and the other spelling
        for (String other : List.of("/training", "/training-centre")) {
            WebServer.get(other, (req, res) -> {
                res.redirect(Training.PATH);
                return "";
            });
        }
        WebServer.get("/matches/:id", new MatchView());
        WebServer.get("/mp/:id", new MpRedirect());

        // seasons of TSG!cheat and TSG!tilt
        WebServer.get("/seasons/:kind", new dev.osunolimits.routes.get.SeasonsPage());
        // replays as videos, also those from the Discord bot
        WebServer.get("/videos", new Videos.ListPage());
        WebServer.get("/videos/settings", new Videos.SettingsPage());
        WebServer.get("/videos/:id", new Videos.Page());
        WebServer.get("/videos/:id/status", new Videos.Status());
        WebServer.post("/videos/upload", new Videos.Upload());
        WebServer.post("/videos/score/:id", new Videos.FromScore());
        WebServer.post("/videos/settings", new Videos.Save());
        WebServer.post("/videos/settings/reset", new Videos.Reset());
        WebServer.post("/videos/skins", new Videos.AddSkin());
        WebServer.post("/videos/skins/delete", new Videos.RemoveSkin());
        WebServer.post("/videos/:id/show", new Videos.Show());
        WebServer.post("/videos/:id/delete", new Videos.Delete());
        WebServer.post("/videos/:id/again", new Videos.Again());

        WebServer.get("/replays", new ReplayList());
        WebServer.post("/replays/submit", new HandleReplaySubmit());
        WebServer.get("/ap/replays", new ApReplayList());
        WebServer.get("/ap/replays/download", new ApReplayDownload());
        WebServer.get("/ap/replays/preview", new dev.osunolimits.routes.ap.get.ReplayPreview());
        WebServer.get("/ap/replays/:id", new dev.osunolimits.routes.ap.get.ReplayChecks(true));
        WebServer.post("/ap/replays/action", new HandleReplayAction());
        WebServer.post("/ap/match/hide", new ToggleMatchHidden());

        // CSRF protection: state-changing admin/API routes are plain GET/POST
        // requests authenticated only by the session cookie. Reject anything a
        // browser marks as coming from another site (links/forms on Discord,
        // other websites). Server-to-server calls send no Sec-Fetch-Site and pass.
        // The admin panel changes state with plain GET links too, so it only
        // accepts requests from this site itself, not from other subdomains.
        WebServer.before("/ap/*", App::requireSameOrigin);
        // a code from the phone before anything in the panel
        WebServer.before("/ap/*", dev.osunolimits.modules.utils.TwoFactor::guard);
        WebServer.before("/api/v1/get_ap_players", dev.osunolimits.modules.utils.TwoFactor::guard);
        WebServer.before("/2fa/*", App::requireSameOrigin);
        // read-only API calls may come from the other taksiegra subdomains,
        // anything that changes data only from this site
        WebServer.before("/api/v1/*", (req, res) -> {
            if ("GET".equals(req.requestMethod())) {
                blockCrossSiteRequest(req, res);
            } else {
                requireSameOrigin(req, res);
            }
        });
        // settings/comment pages may be linked from anywhere; only their form posts are protected
        WebServer.before("/settings/*", (req, res) -> {
            if (!"GET".equals(req.requestMethod())) {
                requireSameOrigin(req, res);
            }
        });
        WebServer.before("/post/*", App::requireSameOrigin);
        WebServer.before("/videos/*", (req, res) -> {
            if (!"GET".equals(req.requestMethod())) {
                requireSameOrigin(req, res);
            }
        });

        // Support osu-style /mp<id> URLs (no slash)
        WebServer.before("/mp*", (req, res) -> {
            String pth = req.pathInfo();
            if (pth != null && pth.matches("^/mp\\d+$")) {
                res.redirect("/matches/" + pth.substring(3));
                spark.Spark.halt();
            }
        });

        WebServer.get("/2fa", new TwoFactorPage(TwoFactorPage.Action.SHOW));
        WebServer.post("/2fa/setup", new TwoFactorPage(TwoFactorPage.Action.SETUP));
        WebServer.post("/2fa/code", new TwoFactorPage(TwoFactorPage.Action.CODE));
        WebServer.post("/2fa/off", new TwoFactorPage(TwoFactorPage.Action.OFF));

        WebServer.get("/settings", new Settings());

        WebServer.get("/settings/customization", new Customization());
        WebServer.get("/settings/auth", new Authentication());
        WebServer.get("/settings/data", new Data());

        WebServer.get("/friends", new Relations());
        WebServer.post("/settings/auth/sessions/delete", new HandleTokenDeletion());
        WebServer.post("/settings/gfx/delete", new HandleGfxDeletion());
        WebServer.post("/settings/data/export", new HandleDataRequest());
        WebServer.post("/settings/data/delete", new HandleAccountDeletion());
        WebServer.post("/settings/avatar", new HandleAvatarChange());
        WebServer.post("/settings/country", new HandleFlagChange());
        WebServer.post("/settings/name", new HandleNameChange());
        WebServer.post("/settings/mode", new HandleModeChange());
        WebServer.post("/settings/userpage", new HandleUserpageChange());
        WebServer.post("/settings/userpage/preview", new HandleUserpagePreview());
        WebServer.post("/settings/discord", new dev.osunolimits.routes.post.settings.customization.HandleDiscordChange());
        WebServer.get("/settings/discord/link/:code", new dev.osunolimits.routes.get.settings.DiscordLink(false));
        WebServer.post("/settings/discord/link/:code", new dev.osunolimits.routes.get.settings.DiscordLink(true));
        WebServer.post("/settings/banner", new HandleBannerChange());
        WebServer.post("/settings/clans/create", new HandleClanCreation());

        WebServer.get("/beatmapset/:id", new BeatmapSetRedirect());
        WebServer.get("/beatmapsets/:id", new BeatmapSetRedirect());
        WebServer.get("/beatmapsets", new ClientRedirect("/beatmaps"));
        WebServer.get("/teams/:id", new ClientRedirect("/clan/:id"));
        WebServer.get("/wiki", new ClientRedirect("/docs/info"));
        WebServer.get("/wiki/*", new ClientRedirect("/docs/*"));
        WebServer.get("/rankings/*", new ClientRedirect("/leaderboard"));
        WebServer.get("/home/changelog", new ClientRedirect("https://taksiegra.ovh/changelog/"));
        WebServer.get("/home/account/edit", new ClientRedirect("/settings"));

        WebServer.get("/login", new Login());
        WebServer.get("/register", new Register());
        WebServer.post("/login", new HandleLogin());
        WebServer.post("/logout", new HandleLogout());
        WebServer.get("/onboarding", new OnBoarding());

        WebServer.get("/auth/recover", new Recover());
        WebServer.post("/recover", new HandleRecovery());
        WebServer.get("/auth/forgot", new ForgotPassword());
        WebServer.post("/auth/forgot", new HandleForgotPassword());
        WebServer.post("/register", new HandleRegister());

        WebServer.post("/post/comment", new HandleComment());
        WebServer.post("/api/v1/delete_comment", new dev.osunolimits.routes.post.HandleCommentDelete());
        WebServer.post("/api/v1/pin_score", new dev.osunolimits.routes.post.HandlePinScore());
        WebServer.post("/api/v1/pin_order", new dev.osunolimits.routes.post.HandlePinOrder());
        WebServer.notFound(new NotFound());
        WebServer.internalServerError(new InternalError());

        WebServer.get("/api/v1/get_ap_players", new GetLastDayPlayerAdmin());
        WebServer.get("/api/v1/get_comments", new GetComments());
        WebServer.get("/api/v1/get_first_places", new GetFirstPlaces());
        WebServer.get("/api/v1/get_player_scores", new GetPlayerScores());
        WebServer.get("/api/v1/get_rank_cache", new GetRankCache());
        WebServer.get("/api/v1/live", new dev.osunolimits.routes.api.get.LiveStatus());
        WebServer.get("/api/v1/get_pp_history", new GetPpHistory());
        WebServer.get("/api/v1/get_playcount_graph", new GetPlaycountGraph());
        WebServer.get("/api/v1/search", new Search());

        WebServer.get("/api/v1/onboarding", new HandleOnBoarding());
        WebServer.post("/api/v1/manage_cl", new HandleClanAction());
        WebServer.post("/api/v1/leave_clan", new HandleClanLeave());
        WebServer.post("/api/v1/join_clan", new HandleClanRequest());
        WebServer.post("/api/v1/update_rel", new HandleRelationship("friend"));
        WebServer.post("/api/v1/update_block", new HandleRelationship("block"));
        WebServer.post("/api/v1/map_tag", new dev.osunolimits.routes.post.HandleMapTag());

        WebServer.post("/api/v1/disband_clan", new HandleClanDisband());
        WebServer.post("/api/v1/handle_favorite", new HandleBeatmapFavorite());

        // actions of the panel change data, so they are POST only (a link or an
        // image on another page can only ever cause a GET)
        WebServer.post("/ap/users/recovery", new RecoverAccount());

        WebServer.get("/ap/bancho", new Bancho());
        WebServer.post("/ap/api/handler", new PubSubHandler());
        WebServer.get("/ap/settings", new ModularSettings());

        WebServer.get("/ap/maprequests", new MapRequests());
        WebServer.get("/ap/deletions", new dev.osunolimits.routes.ap.get.DeletionRequests());
        WebServer.get("/ap/mapranking", new MapRanking());

        WebServer.get("/ap/multiaccs", new Multiaccounts());
        WebServer.get("/ap/anticheat", new AnticheatReports());
        WebServer.post("/ap/anticheat/review", new HandleAnticheatReview());
        WebServer.get("/ap/lazer", new dev.osunolimits.routes.ap.get.LazerFeedback());
        WebServer.post("/ap/lazer/review", new dev.osunolimits.routes.ap.post.HandleLazerFeedback());
        WebServer.get("/ap/replaycheck", new dev.osunolimits.routes.ap.get.ReplayChecks());
        WebServer.post("/ap/replaycheck/upload", new dev.osunolimits.routes.ap.post.HandleReplayCheck(false));
        WebServer.post("/ap/replaycheck/delete", new dev.osunolimits.routes.ap.post.HandleReplayCheck(true));
        WebServer.get("/ap/replaycheck/:id", new dev.osunolimits.routes.ap.get.ReplayChecks());
        WebServer.get("/ap/audit", new Audit());
        WebServer.get("/ap/chat", new ChatExplorer());
        WebServer.get("/ap/start", new Start());
        WebServer.get("/ap/commands", new Commands());
        WebServer.get("/ap/themes", new Themes());
        WebServer.get("/ap/system", new SystemView());
        WebServer.get("/ap/system/cons", new SystemConnections());
        WebServer.get("/ap/system/threads", new SystemThreads());
        WebServer.get("/ap/system/nav", new SystemNav());
        WebServer.get("/ap/system/plugins", new SystemPlugins());
        WebServer.get("/ap/system/cron", new SystemCron());
        WebServer.get("/ap/groups", new Groups());
        WebServer.get("/ap/groups/create", new ManageGroup(Action.CREATE));
        WebServer.get("/ap/groups/edit", new ManageGroup(Action.EDIT));
        WebServer.post("/ap/groups/delete", new ManageGroup(Action.DELETE));
        WebServer.post("/ap/groups/manage", new ProcessManageGroup());
        WebServer.post("/ap/groups/process", new ProcessGroup());
        WebServer.get("/ap/users", new Users());
        WebServer.get("/ap/user", new ApUser());
        WebServer.post("/ap/user/badge/add", new dev.osunolimits.routes.ap.post.HandleBadgeAdd());
        WebServer.post("/ap/user/badge/delete", new dev.osunolimits.routes.ap.post.HandleBadgeDelete());
        WebServer.post("/ap/user/badge/move", new dev.osunolimits.routes.ap.post.HandleBadgeMove());
        WebServer.get("/badge/img/:name", new dev.osunolimits.routes.get.ServeBadge());
        WebServer.get("/film/:name", new dev.osunolimits.routes.get.ServeVideo());
        WebServer.get("/ss/:name", new dev.osunolimits.routes.get.ServeScreenshot());
        WebServer.post("/ap/themes/change", new ChangeTheme());
        WebServer.post("/ap/settings/update", new ChangeSetting());
        WebServer.post("/ap/maprequests/deny", new DenyMapRequest());
        WebServer.post("/ap/deletions/action", new dev.osunolimits.routes.ap.post.HandleDeletionRequest());
        WebServer.post("/ap/mapranking", new HandleMapStatusUpdate());

        WebServer.get("/banner/:id", new GetBanner());

        ShiinaRegistry.registerIconToSettingsGroup("shiina", "fa-solid fa-flask");
        ShiinaRegistry.registerIconToSettingsGroup("donator", "fa-solid fa-users");

        PluginLoader pluginLoader = new PluginLoader();
        pluginLoader.loadPlugins();

        ModuleRegister.reloadModuleConfigurations();

        Runtime.getRuntime().addShutdownHook(new Shutdown());
    }

    /**
     * Blocks cross-site requests using the Sec-Fetch-Site header that every
     * current browser sends. "same-origin", "same-site" (other taksiegra
     * subdomains) and "none" (typed URL / bookmark) are allowed; a missing
     * header (curl, bots, older browsers) is allowed too.
     */
    static void blockCrossSiteRequest(spark.Request req, spark.Response res) {
        String site = req.headers("Sec-Fetch-Site");
        if (site == null) {
            return;
        }
        if (site.equals("same-origin") || site.equals("same-site") || site.equals("none")) {
            return;
        }
        log.warn("Blocked cross-site request to " + req.pathInfo() + " (Sec-Fetch-Site: " + site + ")");
        spark.Spark.halt(403, "Cross-site request blocked");
    }

    /**
     * GET routes under /ap/ that change data. A link opened from an app
     * outside the browser (Discord desktop, mail client) arrives with
     * Sec-Fetch-Site "none", so these must never be reachable that way.
     */
    private static final java.util.Set<String> STATE_CHANGING_GET = java.util.Set.of(
            "/ap/groups/delete", "/ap/groups/process", "/ap/users/recovery");

    /**
     * The path the way the router sees it. Routes are matched on the raw
     * request URI with empty segments ignored, so "/ap//groups/delete" still
     * reaches the "/ap/groups/delete" handler. The checks below must compare
     * the same thing, otherwise a doubled slash walks around them.
     */
    static String routedPath(spark.Request req) {
        String uri = req.uri() == null ? "" : req.uri();
        StringBuilder sb = new StringBuilder();
        for (String part : uri.split("/")) {
            if (!part.isEmpty()) {
                sb.append('/').append(part);
            }
        }
        return sb.length() == 0 ? "/" : sb.toString();
    }

    /**
     * Stricter check for the admin panel and for requests that change data:
     * only "same-origin" passes. A page on another taksiegra subdomain
     * ("same-site") is refused, so an HTML injection there cannot click admin
     * links for a logged-in moderator. A typed URL or bookmark ("none") opens
     * pages with GET, but never an action (/ap/api/* and STATE_CHANGING_GET).
     * A missing header (curl, old browsers) passes everywhere except actions:
     * a forged request needs the victim's browser, and every current browser
     * sends the header.
     */
    static void requireSameOrigin(spark.Request req, spark.Response res) {
        String site = req.headers("Sec-Fetch-Site");
        String path = routedPath(req);
        boolean action = path.startsWith("/ap/api/") || STATE_CHANGING_GET.contains(path);
        if ("same-origin".equals(site)) {
            return;
        }
        if (site == null && !action) {
            return;
        }
        if ("none".equals(site) && "GET".equals(req.requestMethod()) && !action) {
            return;
        }
        log.warn("Blocked request to " + path + " (Sec-Fetch-Site: " + site + ")");
        spark.Spark.halt(403, "Request blocked: open this page from the website itself");
    }
}
