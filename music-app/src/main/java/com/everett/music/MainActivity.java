package com.everett.music;

import android.app.Activity;
import android.content.ComponentName;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.media3.common.MediaItem;
import androidx.media3.session.MediaController;
import androidx.media3.session.SessionToken;

import com.google.common.util.concurrent.ListenableFuture;
import com.yausername.youtubedl_android.YoutubeDL;
import com.yausername.youtubedl_android.YoutubeDLException;
import com.yausername.youtubedl_android.YoutubeDLRequest;
import com.yausername.youtubedl_android.mapper.VideoInfo;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Minimal Java client: yt-dlp search/extraction + Media3 playback. */
public final class MainActivity extends Activity {
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private EditText searchInput;
    private TextView statusText;
    private TextView trackTitle;
    private ProgressBar progress;
    private MediaController controller;
    private ListenableFuture<MediaController> controllerFuture;

    @Override protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        buildUi();
        try {
            YoutubeDL.getInstance().init(getApplicationContext());
            statusText.setText("Ready — search for a song");
        } catch (YoutubeDLException e) {
            statusText.setText("yt-dlp initialization failed: " + e.getMessage());
        }
        connectPlaybackService();
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(22), dp(34), dp(22), dp(22));
        root.setBackgroundColor(Color.rgb(15, 15, 18));

        TextView brand = new TextView(this);
        brand.setText("MUSIC");
        brand.setTextColor(Color.WHITE);
        brand.setTextSize(28);
        root.addView(brand, matchWrap());

        TextView subtitle = new TextView(this);
        subtitle.setText("Search and play music");
        subtitle.setTextColor(Color.LTGRAY);
        root.addView(subtitle, matchWrap());

        searchInput = new EditText(this);
        searchInput.setSingleLine(true);
        searchInput.setHint("What do you want to listen to?");
        searchInput.setHintTextColor(Color.GRAY);
        searchInput.setTextColor(Color.WHITE);
        LinearLayout.LayoutParams inputParams = matchWrap();
        inputParams.topMargin = dp(26);
        root.addView(searchInput, inputParams);

        Button searchButton = new Button(this);
        searchButton.setText("SEARCH");
        root.addView(searchButton, matchWrap());
        searchButton.setOnClickListener(v -> searchAndPlay());

        progress = new ProgressBar(this);
        progress.setVisibility(View.GONE);
        LinearLayout.LayoutParams progressParams = new LinearLayout.LayoutParams(dp(42), dp(42));
        progressParams.gravity = Gravity.CENTER_HORIZONTAL;
        progressParams.topMargin = dp(20);
        root.addView(progress, progressParams);

        trackTitle = new TextView(this);
        trackTitle.setTextColor(Color.WHITE);
        trackTitle.setTextSize(18);
        trackTitle.setPadding(0, dp(28), 0, dp(8));
        root.addView(trackTitle, matchWrap());

        statusText = new TextView(this);
        statusText.setTextColor(Color.LTGRAY);
        statusText.setTextSize(14);
        statusText.setPadding(0, dp(8), 0, dp(16));
        root.addView(statusText, matchWrap());

        Button playPause = new Button(this);
        playPause.setText("PLAY / PAUSE");
        root.addView(playPause, matchWrap());
        playPause.setOnClickListener(v -> {
            if (controller == null) toast("Player is still connecting");
            else if (controller.isPlaying()) controller.pause();
            else controller.play();
        });
        setContentView(root);
    }

    private void connectPlaybackService() {
        SessionToken token = new SessionToken(this,
                new ComponentName(this, MusicPlaybackService.class));
        controllerFuture = new MediaController.Builder(this, token).buildAsync();
        controllerFuture.addListener(() -> {
            try { controller = controllerFuture.get(); }
            catch (Exception e) { statusText.setText("Playback service unavailable: " + e.getMessage()); }
        }, getMainExecutor());
    }

    private void searchAndPlay() {
        String query = searchInput.getText().toString().trim();
        if (query.isEmpty()) { searchInput.setError("Enter a song or artist"); return; }
        if (controller == null) { toast("Player is still connecting — try again shortly"); return; }

        progress.setVisibility(View.VISIBLE);
        statusText.setText("Searching YouTube…");
        trackTitle.setText("");

        worker.execute(() -> {
            try {
                YoutubeDLRequest searchRequest = new YoutubeDLRequest("ytsearch1:" + query);
                searchRequest.addOption("--no-warnings");
                searchRequest.addOption("--no-playlist");
                VideoInfo searchInfo = YoutubeDL.getInstance().getInfo(searchRequest);
                String pageUrl = searchInfo.getUrl();
                if (pageUrl == null || pageUrl.isEmpty())
                    throw new IllegalStateException("yt-dlp returned no search result");

                YoutubeDLRequest streamRequest = new YoutubeDLRequest(pageUrl);
                streamRequest.addOption("-f", "bestaudio/best");
                streamRequest.addOption("--no-playlist");
                streamRequest.addOption("--no-warnings");
                VideoInfo streamInfo = YoutubeDL.getInstance().getInfo(streamRequest);
                String streamUrl = streamInfo.getUrl();
                String title = streamInfo.getTitle();
                if (streamUrl == null || streamUrl.isEmpty())
                    throw new IllegalStateException("No audio stream was returned");

                runOnUiThread(() -> {
                    progress.setVisibility(View.GONE);
                    trackTitle.setText(title == null ? query : title);
                    statusText.setText("Now playing");
                    controller.setMediaItem(MediaItem.fromUri(streamUrl));
                    controller.prepare();
                    controller.play();
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    progress.setVisibility(View.GONE);
                    statusText.setText("Couldn't play this search: " + e.getMessage());
                });
            }
        });
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
    }
    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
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
