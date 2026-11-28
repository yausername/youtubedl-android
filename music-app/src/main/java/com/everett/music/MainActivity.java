package com.everett.music;

import android.content.ComponentName;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.IntentSenderRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.credentials.Credential;
import androidx.credentials.CredentialManager;
import androidx.credentials.CredentialManagerCallback;
import androidx.credentials.CustomCredential;
import androidx.credentials.GetCredentialRequest;
import androidx.credentials.GetCredentialResponse;
import androidx.credentials.exceptions.GetCredentialException;
import androidx.media3.common.MediaItem;
import androidx.media3.session.MediaController;
import androidx.media3.session.SessionToken;

import com.google.android.gms.auth.api.identity.AuthorizationRequest;
import com.google.android.gms.auth.api.identity.AuthorizationResult;
import com.google.android.gms.auth.api.identity.Identity;
import com.google.android.gms.common.api.ApiException;
import com.google.android.gms.common.api.Scope;
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption;
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential;
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException;
import com.google.common.util.concurrent.ListenableFuture;
import com.yausername.youtubedl_android.YoutubeDL;
import com.yausername.youtubedl_android.YoutubeDLException;
import com.yausername.youtubedl_android.YoutubeDLRequest;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Native YouTube Music-inspired UI, yt-dlp search, Media3 playback and Google account linking. */
public final class MainActivity extends AppCompatActivity {
    private static final int BG = Color.rgb(3, 3, 3);
    private static final int MUTED = Color.rgb(166, 166, 166);
    private static final int TEAL = Color.rgb(9, 37, 42);
    private static final String YOUTUBE_READ_SCOPE = "https://www.googleapis.com/auth/youtube.readonly";

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private CredentialManager credentialManager;
    private ActivityResultLauncher<IntentSenderRequest> authorizationLauncher;
    private EditText searchInput;
    private TextView statusText, trackTitle, trackArtist, accountButton, playButton;
    private ProgressBar progress;
    private LinearLayout content;
    private MediaController controller;
    private ListenableFuture<MediaController> controllerFuture;
    private String signedInEmail = "";
    private String youtubeAccessToken = "";
    private String currentTitle = "Pick something to play";
    private String currentArtist = "Your music starts here";
    private String lastQuery = "";

    @Override protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(Color.rgb(6, 23, 27));
        getWindow().setNavigationBarColor(Color.rgb(25, 25, 25));
        credentialManager = CredentialManager.create(this);
        authorizationLauncher = registerForActivityResult(
                new ActivityResultContracts.StartIntentSenderForResult(), result -> {
                    if (result.getResultCode() != RESULT_OK || result.getData() == null) {
                        setStatus("YouTube permission was not granted");
                        return;
                    }
                    try {
                        AuthorizationResult auth = Identity.getAuthorizationClient(this)
                                .getAuthorizationResultFromIntent(result.getData());
                        onYouTubeAuthorized(auth.getAccessToken());
                    } catch (ApiException e) {
                        setStatus("YouTube authorization failed: " + e.getStatusCode());
                    }
                });
        buildUi();
        try {
            YoutubeDL.getInstance().init(getApplicationContext());
            setStatus("Ready — search for a song");
        } catch (YoutubeDLException e) {
            setStatus("yt-dlp setup failed: " + e.getMessage());
        }
        connectPlaybackService();
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(18), dp(8), dp(18), dp(8));
        header.setBackground(gradient(0xff09252a, 0xff06171b, 0xff030303));
        root.addView(header, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout brandRow = new LinearLayout(this);
        brandRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView logo = label("▶", 18, Color.WHITE, true);
        logo.setGravity(Gravity.CENTER);
        logo.setBackground(circle(0xffe62117));
        brandRow.addView(logo, new LinearLayout.LayoutParams(dp(30), dp(30)));
        TextView brand = label("Music", 27, Color.WHITE, true);
        brand.setPadding(dp(8), 0, 0, 0);
        brandRow.addView(brand, new LinearLayout.LayoutParams(0, -2, 1));
        accountButton = label("Sign in", 13, Color.WHITE, true);
        accountButton.setGravity(Gravity.CENTER);
        accountButton.setPadding(dp(12), dp(8), dp(12), dp(8));
        accountButton.setBackground(round(0xff262626, 24));
        accountButton.setOnClickListener(v -> signInWithGoogle());
        brandRow.addView(accountButton);
        header.addView(brandRow);

        HorizontalScrollView chipsScroll = new HorizontalScrollView(this);
        chipsScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout chips = new LinearLayout(this);
        chips.setPadding(0, dp(15), 0, dp(5));
        String[] categories = {"Podcasts", "Energize", "Relax", "Workout", "Feel good"};
        for (String category : categories) {
            TextView chip = label(category, 13, Color.WHITE, false);
            chip.setPadding(dp(14), dp(9), dp(14), dp(9));
            chip.setBackground(round(0xff252525, 12));
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-2, -2);
            cp.rightMargin = dp(8);
            chips.addView(chip, cp);
            chip.setOnClickListener(v -> {
                searchInput.setText(category + " music mix");
                searchAndPlay();
            });
        }
        chipsScroll.addView(chips);
        header.addView(chipsScroll);

        LinearLayout searchRow = new LinearLayout(this);
        searchRow.setGravity(Gravity.CENTER_VERTICAL);
        searchRow.setPadding(0, dp(7), 0, dp(4));
        searchInput = new EditText(this);
        searchInput.setSingleLine(true);
        searchInput.setTextColor(Color.WHITE);
        searchInput.setHintTextColor(0xff999999);
        searchInput.setHint("Search songs, artists, albums");
        searchInput.setTextSize(14);
        searchInput.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        searchInput.setPadding(dp(14), 0, dp(10), 0);
        searchInput.setBackground(round(0xff242424, 12));
        searchRow.addView(searchInput, new LinearLayout.LayoutParams(0, dp(46), 1));
        Button go = new Button(this);
        go.setText("GO");
        go.setTextColor(Color.WHITE);
        go.setTextSize(12);
        go.setAllCaps(false);
        go.setBackground(round(0xffe62117, 12));
        LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(dp(58), dp(46));
        gp.leftMargin = dp(8);
        searchRow.addView(go, gp);
        go.setOnClickListener(v -> searchAndPlay());
        searchInput.setOnEditorActionListener((v, action, event) -> {
            if (action == EditorInfo.IME_ACTION_SEARCH) { searchAndPlay(); return true; }
            return false;
        });
        header.addView(searchRow);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(12), dp(16), dp(24));
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        addSectionTitle(content, "Your music");
        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(3);
        String[] names = {"SOAD", "Late night", "Morning", "Heavy rotation", "Red hands", "Energize", "Toxicity", "Favorites", "Discover"};
        int[] colors = {0xff78350f,0xff31102b,0xff0284c7,0xff374151,0xff991b1b,0xffb45309,0xff451a03,0xff581c87,0xffa16207};
        for (int i = 0; i < names.length; i++) {
            final String name = names[i];
            TextView tile = label(name, 13, Color.WHITE, true);
            tile.setGravity(Gravity.BOTTOM | Gravity.LEFT);
            tile.setPadding(dp(9), dp(8), dp(7), dp(9));
            tile.setBackground(gradient(colors[i], darken(colors[i])));
            GridLayout.LayoutParams p = new GridLayout.LayoutParams();
            p.width = 0;
            p.height = dp(108);
            p.columnSpec = GridLayout.spec(i % 3, 1f);
            p.setMargins(dp(3), dp(3), dp(3), dp(3));
            grid.addView(tile, p);
            tile.setOnClickListener(v -> {
                searchInput.setText(name + " music");
                searchAndPlay();
            });
        }
        content.addView(grid);

        addSectionTitle(content, "Forgotten favorites");
        LinearLayout favorites = new LinearLayout(this);
        favorites.setOrientation(LinearLayout.HORIZONTAL);
        String[] favs = {"Your old favorites", "Songs to rediscover"};
        int[] favColors = {0xff1e293b,0xff581c87};
        for (int i = 0; i < favs.length; i++) {
            final String name = favs[i];
            TextView card = label(name, 14, Color.WHITE, true);
            card.setGravity(Gravity.BOTTOM | Gravity.LEFT);
            card.setPadding(dp(12), dp(10), dp(12), dp(12));
            card.setBackground(gradient(favColors[i], 0xff111111));
            LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(0, dp(116), 1);
            fp.setMargins(dp(3), 0, dp(5), 0);
            favorites.addView(card, fp);
            card.setOnClickListener(v -> {
                searchInput.setText(name);
                searchAndPlay();
            });
        }
        content.addView(favorites);

        statusText = label("Ready — sign in to connect your YouTube account", 12, MUTED, false);
        statusText.setPadding(dp(4), dp(18), dp(4), dp(10));
        content.addView(statusText);

        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.VERTICAL);
        footer.setBackgroundColor(0xff212121);
        footer.setPadding(dp(12), dp(8), dp(12), dp(6));
        root.addView(footer, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout mini = new LinearLayout(this);
        mini.setGravity(Gravity.CENTER_VERTICAL);
        TextView artwork = label("♪", 22, Color.WHITE, true);
        artwork.setGravity(Gravity.CENTER);
        artwork.setBackground(gradient(0xff444444, 0xff181818));
        mini.addView(artwork, new LinearLayout.LayoutParams(dp(42), dp(42)));
        LinearLayout songInfo = new LinearLayout(this);
        songInfo.setOrientation(LinearLayout.VERTICAL);
        songInfo.setPadding(dp(10), 0, 0, 0);
        trackTitle = label(currentTitle, 13, Color.WHITE, true);
        trackArtist = label(currentArtist, 11, 0xffaaaaaa, false);
        songInfo.addView(trackTitle);
        songInfo.addView(trackArtist);
        mini.addView(songInfo, new LinearLayout.LayoutParams(0, -2, 1));
        playButton = label("▶", 22, Color.WHITE, true);
        playButton.setGravity(Gravity.CENTER);
        mini.addView(playButton, new LinearLayout.LayoutParams(dp(44), dp(44)));
        playButton.setOnClickListener(v -> {
            if (controller == null) toast("Player is connecting");
            else if (controller.isPlaying()) { controller.pause(); playButton.setText("▶"); }
            else { controller.play(); playButton.setText("Ⅱ"); }
        });
        footer.addView(mini);
        View progressLine = new View(this);
        progressLine.setBackgroundColor(0xff555555);
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(-1, dp(2));
        pl.topMargin = dp(6);
        footer.addView(progressLine, pl);

        LinearLayout nav = new LinearLayout(this);
        nav.setGravity(Gravity.CENTER);
        nav.setPadding(0, dp(8), 0, dp(2));
        String[] tabs = {"⌂\nHome", "◎\nExplore", "▣\nLibrary"};
        for (String tab : tabs) {
            TextView item = label(tab, 12, Color.WHITE, true);
            item.setGravity(Gravity.CENTER);
            nav.addView(item, new LinearLayout.LayoutParams(0, dp(48), 1));
            item.setOnClickListener(v -> {
                String name = tab.substring(tab.indexOf('\n') + 1);
                if ("Home".equals(name)) showHome();
                else if ("Explore".equals(name)) showExplore();
                else showLibrary();
            });
        }
        footer.addView(nav);
        setContentView(root);
    }

    private void showHome() {
        setStatus(signedInEmail.isEmpty() ? "Home • sign in to connect YouTube" : "Home • " + signedInEmail);
    }

    private void showExplore() {
        content.removeAllViews();
        addSectionTitle(content, "Explore");
        addExploreCard("New releases", "Search the latest tracks and artists");
        addExploreCard("Moods & genres", "Try Relax, Workout, Focus or Energize");
        addExploreCard("Made for you", "Search an artist to start a personalized mix");
        setStatus("Explore • tap a collection to search");
    }

    private void showLibrary() {
        content.removeAllViews();
        addSectionTitle(content, "Your library");
        addExploreCard("Search history", lastQuery.isEmpty() ? "Your recent searches will appear here" : lastQuery);
        addExploreCard("Google account", signedInEmail.isEmpty() ? "Sign in to connect your Google account" : signedInEmail);
        if (youtubeAccessToken.isEmpty()) {
            addExploreCard("YouTube playlists", "Sign in and grant YouTube read access to load your playlists");
        } else {
            addExploreCard("Your YouTube playlists", "Loading playlists from your account…");
            loadYouTubePlaylists();
        }
        setStatus("Library");
    }

    private void loadYouTubePlaylists() {
        final String token = youtubeAccessToken;
        worker.execute(() -> {
            HttpURLConnection connection = null;
            try {
                URL url = new URL("https://www.googleapis.com/youtube/v3/playlists?part=snippet,contentDetails&mine=true&maxResults=50");
                connection = (HttpURLConnection) url.openConnection();
                connection.setRequestMethod("GET");
                connection.setRequestProperty("Authorization", "Bearer " + token);
                connection.setConnectTimeout(12000);
                connection.setReadTimeout(12000);
                int code = connection.getResponseCode();
                InputStream stream = code >= 200 && code < 300
                        ? connection.getInputStream() : connection.getErrorStream();
                StringBuilder body = new StringBuilder();
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream))) {
                    String line;
                    while ((line = reader.readLine()) != null) body.append(line);
                }
                if (code < 200 || code >= 300) throw new IllegalStateException("YouTube API HTTP " + code);
                JSONObject json = new JSONObject(body.toString());
                org.json.JSONArray items = json.optJSONArray("items");
                runOnUiThread(() -> {
                    content.removeAllViews();
                    addSectionTitle(content, "Your library");
                    addExploreCard("Google account", signedInEmail);
                    if (items == null || items.length() == 0) {
                        addExploreCard("No public playlists returned", "YouTube did not return any playlists for this account");
                    } else {
                        for (int i = 0; i < items.length(); i++) {
                            JSONObject item = items.optJSONObject(i);
                            if (item == null) continue;
                            JSONObject snippet = item.optJSONObject("snippet");
                            JSONObject details = item.optJSONObject("contentDetails");
                            String title = snippet == null ? "YouTube playlist" : snippet.optString("title", "YouTube playlist");
                            String count = details == null ? "" : details.optString("itemCount", "");
                            addExploreCard(title, count.isEmpty() ? "YouTube playlist" : count + " videos");
                        }
                    }
                    setStatus("Loaded playlists from YouTube");
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    setStatus("Couldn't load YouTube playlists: " + e.getMessage());
                    addExploreCard("Playlist sync unavailable", "Tap Library again after reconnecting your YouTube account");
                });
            } finally {
                if (connection != null) connection.disconnect();
            }
        });
    }

    private void addExploreCard(String title, String detail) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14), dp(13), dp(14), dp(13));
        card.setBackground(round(0xff202020, 14));
        TextView t = label(title, 16, Color.WHITE, true);
        TextView d = label(detail, 12, MUTED, false);
        d.setPadding(0, dp(5), 0, 0);
        card.addView(t);
        card.addView(d);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.bottomMargin = dp(9);
        content.addView(card, p);
        card.setOnClickListener(v -> {
            searchInput.setText(title);
            searchAndPlay();
        });
    }

    private void addSectionTitle(LinearLayout parent, String text) {
        TextView title = label(text, 22, Color.WHITE, true);
        title.setPadding(dp(2), dp(8), 0, dp(12));
        parent.addView(title);
    }

    private void signInWithGoogle() {
        String clientId = getString(com.everett.music.R.string.google_web_client_id);
        if (clientId.startsWith("YOUR_")) {
            toast("Add your Google Web OAuth client ID in res/values/strings.xml first");
            setStatus("Google sign-in needs your OAuth client ID");
            return;
        }
        GetSignInWithGoogleOption googleOption =
                new GetSignInWithGoogleOption.Builder(clientId).build();
        GetCredentialRequest request = new GetCredentialRequest.Builder()
                .addCredentialOption(googleOption).build();
        credentialManager.getCredentialAsync(
                this, request, null, getMainExecutor(),
                new CredentialManagerCallback<GetCredentialResponse, GetCredentialException>() {
                    @Override public void onResult(GetCredentialResponse response) {
                        Credential credential = response.getCredential();
                        if (credential instanceof CustomCredential
                                && GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                                .equals(credential.getType())) {
                            try {
                                GoogleIdTokenCredential google =
                                        GoogleIdTokenCredential.createFrom(((CustomCredential) credential).getData());
                                signedInEmail = google.getEmail();
                                accountButton.setText("✓ " + (signedInEmail == null ? "Google" : signedInEmail));
                                setStatus("Signed in as " + signedInEmail + " • requesting YouTube access…");
                                authorizeYouTube();
                            } catch (GoogleIdTokenParsingException e) {
                                setStatus("Google sign-in response could not be read");
                            }
                        } else {
                            setStatus("Google returned an unsupported sign-in credential");
                        }
                    }
                    @Override public void onError(GetCredentialException e) {
                        setStatus("Google sign-in failed: " + e.getMessage());
                    }
                });
    }

    private void authorizeYouTube() {
        AuthorizationRequest request = AuthorizationRequest.builder()
                .setRequestedScopes(Arrays.asList(new Scope(YOUTUBE_READ_SCOPE)))
                .build();
        Identity.getAuthorizationClient(this).authorize(request)
                .addOnSuccessListener(result -> {
                    if (result.hasResolution()) {
                        authorizationLauncher.launch(new IntentSenderRequest.Builder(
                                result.getPendingIntent().getIntentSender()).build());
                    } else {
                        onYouTubeAuthorized(result.getAccessToken());
                    }
                })
                .addOnFailureListener(e -> setStatus("Could not request YouTube access: " + e.getMessage()));
    }

    private void onYouTubeAuthorized(String accessToken) {
        if (accessToken == null || accessToken.isEmpty()) {
            setStatus("Google signed in, but YouTube access was not returned");
            return;
        }
        youtubeAccessToken = accessToken;
        setStatus("Google connected • checking your YouTube channel…");
        worker.execute(() -> {
            HttpURLConnection connection = null;
            try {
                URL url = new URL("https://www.googleapis.com/youtube/v3/channels?part=snippet&mine=true");
                connection = (HttpURLConnection) url.openConnection();
                connection.setRequestMethod("GET");
                connection.setRequestProperty("Authorization", "Bearer " + accessToken);
                connection.setConnectTimeout(12000);
                connection.setReadTimeout(12000);
                int code = connection.getResponseCode();
                InputStream stream = code >= 200 && code < 300
                        ? connection.getInputStream() : connection.getErrorStream();
                StringBuilder body = new StringBuilder();
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream))) {
                    String line;
                    while ((line = reader.readLine()) != null) body.append(line);
                }
                if (code < 200 || code >= 300) throw new IllegalStateException("YouTube API HTTP " + code);
                JSONObject json = new JSONObject(body.toString());
                String channel = "YouTube account connected";
                if (json.optJSONArray("items") != null && json.optJSONArray("items").length() > 0) {
                    channel = json.optJSONArray("items").getJSONObject(0)
                            .getJSONObject("snippet").optString("title", channel);
                }
                String finalChannel = channel;
                runOnUiThread(() -> setStatus("Connected to YouTube • " + finalChannel));
            } catch (Exception e) {
                runOnUiThread(() -> setStatus("Google signed in; YouTube API check failed: " + e.getMessage()));
            } finally {
                if (connection != null) connection.disconnect();
            }
        });
    }

    private void connectPlaybackService() {
        SessionToken token = new SessionToken(this,
                new ComponentName(this, MusicPlaybackService.class));
        controllerFuture = new MediaController.Builder(this, token).buildAsync();
        controllerFuture.addListener(() -> {
            try { controller = controllerFuture.get(); }
            catch (Exception e) { setStatus("Playback service unavailable: " + e.getMessage()); }
        }, getMainExecutor());
    }

    private void searchAndPlay() {
        String query = searchInput.getText().toString().trim();
        if (query.isEmpty()) { searchInput.setError("Enter a song or artist"); return; }
        if (controller == null) { toast("Player is still connecting — try again shortly"); return; }
        lastQuery = query;
        setStatus("Searching YouTube for " + query + "…");
        worker.execute(() -> {
            try {
                YoutubeDLRequest request = new YoutubeDLRequest("ytsearch1:" + query);
                request.addOption("-f", "bestaudio/best");
                request.addOption("--no-warnings");
                request.addOption("--no-playlist");
                var info = YoutubeDL.getInstance().getInfo(request);
                String streamUrl = info.getUrl();
                String title = info.getTitle();
                String uploader = info.getUploader();
                if (streamUrl == null || streamUrl.isEmpty())
                    throw new IllegalStateException("No playable audio stream was returned");
                runOnUiThread(() -> {
                    currentTitle = title == null ? query : title;
                    currentArtist = uploader == null ? "YouTube" : uploader;
                    trackTitle.setText(currentTitle);
                    trackArtist.setText(currentArtist);
                    controller.setMediaItem(MediaItem.fromUri(Uri.parse(streamUrl)));
                    controller.prepare();
                    controller.play();
                    playButton.setText("Ⅱ");
                    setStatus("Now playing • " + currentTitle);
                });
            } catch (Exception e) {
                runOnUiThread(() -> setStatus("Couldn't play this result: " + e.getMessage()));
            }
        });
    }

    private TextView label(String text, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, size);
        view.setTextColor(color);
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return view;
    }
    private GradientDrawable round(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        return d;
    }
    private GradientDrawable circle(int color) {
        GradientDrawable d = round(color, 50);
        return d;
    }
    private GradientDrawable gradient(int start, int end) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{start, end});
        d.setCornerRadius(dp(12));
        return d;
    }
    private GradientDrawable gradient(int a, int b, int c) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{a, b, c});
        return d;
    }
    private int darken(int color) {
        return Color.rgb((int)(Color.red(color)*0.35f),
                (int)(Color.green(color)*0.35f), (int)(Color.blue(color)*0.35f));
    }
    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
    private void setStatus(String value) {
        if (statusText != null) statusText.setText(value);
    }
    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }
    @Override protected void onDestroy() {
        if (controllerFuture != null) MediaController.releaseFuture(controllerFuture);
        worker.shutdownNow();
        super.onDestroy();
    }
}
