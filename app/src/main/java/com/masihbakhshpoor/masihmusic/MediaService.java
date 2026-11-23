package com.masihbakhshpoor.masihmusic;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.graphics.BitmapFactory;
import android.media.MediaMetadata;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Build;
import android.os.IBinder;

// Foreground service that shows the playing song in the phone's
// notification panel and on the lock screen, with prev / play-pause / next
// controls, so the user can manage playback without opening the app.
public class MediaService extends Service {
    public static final String ACTION_UPDATE = "com.masihbakhshpoor.masihmusic.UPDATE";
    public static final String ACTION_STOP = "com.masihbakhshpoor.masihmusic.STOP";
    public static final String ACTION_CONTROL = "com.masihbakhshpoor.masihmusic.CONTROL";
    public static final String EXTRA_CONTROL = "control";
    private static final String CHANNEL_ID = "masih_music_playback";
    private static final int NOTIF_ID = 42;

    private MediaSession session;
    private String title = "Masih Music";
    private String artist = "";
    private boolean playing = false;

    @Override
    public void onCreate() {
        super.onCreate();
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL_ID, "Music playback", NotificationManager.IMPORTANCE_LOW);
            ch.setDescription("Now playing controls");
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        }
        session = new MediaSession(this, "MasihMusicSession");
        session.setCallback(new MediaSession.Callback() {
            @Override public void onPlay() { sendControl("toggle"); }
            @Override public void onPause() { sendControl("toggle"); }
            @Override public void onSkipToNext() { sendControl("next"); }
            @Override public void onSkipToPrevious() { sendControl("prev"); }
            @Override public void onStop() { sendControl("stop"); }
        });
        session.setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS
                | MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS);
    }

    private void sendControl(String control) {
        Intent i = new Intent(this, ControlRelay.class);
        i.setAction(ACTION_CONTROL);
        i.putExtra(EXTRA_CONTROL, control);
        sendBroadcast(i);
    }

    private PendingIntent controlIntent(String control, int requestCode) {
        Intent i = new Intent(this, ControlRelay.class);
        i.setAction(ACTION_CONTROL);
        i.putExtra(EXTRA_CONTROL, control);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getBroadcast(this, requestCode, i, flags);
    }

    private Notification buildNotification() {
        Intent open = new Intent(this, MainActivity.class);
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        int cflags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) cflags |= PendingIntent.FLAG_IMMUTABLE;
        PendingIntent content = PendingIntent.getActivity(this, 0, open, cflags);

        session.setMetadata(new MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, artist)
                .putString(MediaMetadata.METADATA_KEY_ALBUM, "Masih Music")
                .build());
        session.setPlaybackState(new PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE
                        | PlaybackState.ACTION_PLAY_PAUSE
                        | PlaybackState.ACTION_SKIP_TO_NEXT | PlaybackState.ACTION_SKIP_TO_PREVIOUS
                        | PlaybackState.ACTION_STOP)
                .setState(playing ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED, 0, 1f)
                .build());
        session.setActive(true);

        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) b = new Notification.Builder(this, CHANNEL_ID);
        else b = new Notification.Builder(this);
        b.setContentTitle(title)
                .setContentText(artist)
                .setSubText("Masih Music")
                .setSmallIcon(R.drawable.ic_stat_music)
                .setLargeIcon(BitmapFactory.decodeResource(getResources(), R.mipmap.ic_launcher))
                .setContentIntent(content)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setShowWhen(false)
                .setOngoing(playing)
                .addAction(android.R.drawable.ic_media_previous, "Previous", controlIntent("prev", 1))
                .addAction(playing ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play,
                        playing ? "Pause" : "Play", controlIntent("toggle", 2))
                .addAction(android.R.drawable.ic_media_next, "Next", controlIntent("next", 3))
                .setStyle(new Notification.MediaStyle()
                        .setMediaSession(session.getSessionToken())
                        .setShowActionsInCompactView(0, 1, 2));
        return b.build();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }
        if (intent != null) {
            title = intent.getStringExtra("title");
            if (title == null || title.isEmpty()) title = "Masih Music";
            artist = intent.getStringExtra("artist");
            if (artist == null) artist = "";
            playing = intent.getBooleanExtra("playing", false);
        }
        startForeground(NOTIF_ID, buildNotification());
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        if (session != null) { session.setActive(false); session.release(); }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }
}
