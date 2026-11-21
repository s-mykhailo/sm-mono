package com.smykhailo.mono;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.SharedPreferences;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.ImageDecoder;
import android.graphics.Paint;
import android.media.MediaMetadata;
import android.media.Rating;
import android.media.session.MediaController;
import android.media.session.MediaSession;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import java.util.List;
import java.util.Locale;

public class MonoListener extends NotificationListenerService {

    static volatile MonoListener instance;
    static volatile String lastSourcePkg;

    private static final String CH = "mono_media";
    private static final int NID = 7;
    private static final long SNOOZE_MS = 365L * 24 * 3600 * 1000;

    private final Handler h = new Handler(Looper.getMainLooper());
    private MediaSessionManager msm;
    private NotificationManager nm;
    private MediaSession session;
    private MediaController source;
    private Bitmap artSrc, artGray;
    private String artUriSrc;

    private final MediaSessionManager.OnActiveSessionsChangedListener sessionsListener =
            controllers -> pick(controllers);

    private final MediaController.Callback cb = new MediaController.Callback() {
        @Override public void onMetadataChanged(MediaMetadata m) { pushMeta(); post(); }
        @Override public void onPlaybackStateChanged(PlaybackState s) { pushState(); post(); }
        @Override public void onSessionDestroyed() { detach(); pickNow(); }
    };

    static SharedPreferences prefs(android.content.Context c) {
        return c.getSharedPreferences("mono", MODE_PRIVATE);
    }

    @Override
    public void onListenerConnected() {
        instance = this;
        nm = getSystemService(NotificationManager.class);
        NotificationChannel ch = new NotificationChannel(CH, "Монохромний плеєр", NotificationManager.IMPORTANCE_LOW);
        ch.setShowBadge(false);
        ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(ch);

        session = new MediaSession(this, "SMMono");
        session.setCallback(new MediaSession.Callback() {
            @Override public void onPlay() { if (source != null) source.getTransportControls().play(); }
            @Override public void onPause() { if (source != null) source.getTransportControls().pause(); }
            @Override public void onStop() { if (source != null) source.getTransportControls().stop(); }
            @Override public void onSkipToNext() { if (source != null) source.getTransportControls().skipToNext(); }
            @Override public void onSkipToPrevious() { if (source != null) source.getTransportControls().skipToPrevious(); }
            @Override public void onSeekTo(long pos) { if (source != null) source.getTransportControls().seekTo(pos); }
            @Override public void onFastForward() { if (source != null) source.getTransportControls().fastForward(); }
            @Override public void onRewind() { if (source != null) source.getTransportControls().rewind(); }
            @Override public void onSetRating(Rating r) { if (source != null) source.getTransportControls().setRating(r); }
            @Override public void onCustomAction(String action, Bundle extras) {
                if (source != null) source.getTransportControls().sendCustomAction(action, extras);
            }
        }, h);

        msm = getSystemService(MediaSessionManager.class);
        ComponentName cn = new ComponentName(this, MonoListener.class);
        try {
            msm.addOnActiveSessionsChangedListener(sessionsListener, cn, h);
        } catch (SecurityException ignored) { }
        pickNow();
    }

    @Override
    public void onListenerDisconnected() {
        try { msm.removeOnActiveSessionsChangedListener(sessionsListener); } catch (Exception ignored) { }
        detach();
        if (session != null) { session.release(); session = null; }
        instance = null;
    }

    void refresh() { h.post(() -> { if (!enabled()) detach(); pickNow(); }); }

    private boolean enabled() { return prefs(this).getBoolean("enabled", true); }
    private boolean hideOriginal() { return prefs(this).getBoolean("hide", true); }

    private void pickNow() {
        try {
            pick(msm.getActiveSessions(new ComponentName(this, MonoListener.class)));
        } catch (Exception ignored) { }
    }

    private static boolean isPlaying(MediaController c) {
        PlaybackState s = c.getPlaybackState();
        if (s == null) return false;
        int st = s.getState();
        return st == PlaybackState.STATE_PLAYING || st == PlaybackState.STATE_BUFFERING
                || st == PlaybackState.STATE_CONNECTING;
    }

    private void pick(List<MediaController> list) {
        if (!enabled() || list == null) return;
        MediaController best = null;
        for (MediaController c : list) {
            if (getPackageName().equals(c.getPackageName())) continue;
            if (isPlaying(c)) { best = c; break; }
            if (best == null && c.getPlaybackState() != null
                    && c.getPlaybackState().getState() != PlaybackState.STATE_NONE
                    && c.getPlaybackState().getState() != PlaybackState.STATE_STOPPED) best = c;
        }
        if (best == null) return;
        if (source != null && source.getSessionToken().equals(best.getSessionToken())) return;
        // Don't steal from a playing source because some other paused session got reordered.
        if (source != null && isPlaying(source) && !isPlaying(best)) return;
        attach(best);
    }

    private void attach(MediaController c) {
        if (source != null) source.unregisterCallback(cb);
        source = c;
        lastSourcePkg = c.getPackageName();
        artSrc = null; artGray = null; artUriSrc = null;
        c.registerCallback(cb, h);
        session.setSessionActivity(c.getSessionActivity());
        session.setActive(true);
        pushMeta();
        pushState();
        post();
        hideExisting();
    }

    private void detach() {
        if (source != null) source.unregisterCallback(cb);
        source = null;
        if (session != null) session.setActive(false);
        if (nm != null) nm.cancel(NID);
    }

    // ---------- metadata ----------

    private static final String[] TEXT_KEYS = {
            MediaMetadata.METADATA_KEY_TITLE, MediaMetadata.METADATA_KEY_ARTIST,
            MediaMetadata.METADATA_KEY_ALBUM, MediaMetadata.METADATA_KEY_ALBUM_ARTIST,
            MediaMetadata.METADATA_KEY_AUTHOR, MediaMetadata.METADATA_KEY_WRITER,
            MediaMetadata.METADATA_KEY_COMPOSER, MediaMetadata.METADATA_KEY_GENRE,
            MediaMetadata.METADATA_KEY_DATE, MediaMetadata.METADATA_KEY_COMPILATION,
            MediaMetadata.METADATA_KEY_DISPLAY_TITLE, MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE,
            MediaMetadata.METADATA_KEY_DISPLAY_DESCRIPTION, MediaMetadata.METADATA_KEY_MEDIA_ID,
    };
    private static final String[] LONG_KEYS = {
            MediaMetadata.METADATA_KEY_DURATION, MediaMetadata.METADATA_KEY_YEAR,
            MediaMetadata.METADATA_KEY_TRACK_NUMBER, MediaMetadata.METADATA_KEY_NUM_TRACKS,
            MediaMetadata.METADATA_KEY_DISC_NUMBER,
    };

    private void pushMeta() {
        if (source == null || session == null) return;
        MediaMetadata m = source.getMetadata();
        if (m == null) { session.setMetadata(null); return; }
        MediaMetadata.Builder b = new MediaMetadata.Builder();
        for (String k : TEXT_KEYS) if (m.containsKey(k)) b.putText(k, m.getText(k));
        for (String k : LONG_KEYS) if (m.containsKey(k)) b.putLong(k, m.getLong(k));
        try {
            if (m.containsKey(MediaMetadata.METADATA_KEY_RATING))
                b.putRating(MediaMetadata.METADATA_KEY_RATING, m.getRating(MediaMetadata.METADATA_KEY_RATING));
            if (m.containsKey(MediaMetadata.METADATA_KEY_USER_RATING))
                b.putRating(MediaMetadata.METADATA_KEY_USER_RATING, m.getRating(MediaMetadata.METADATA_KEY_USER_RATING));
        } catch (Exception ignored) { }

        Bitmap gray = grayArt(m);
        if (gray != null) {
            b.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, gray);
            b.putBitmap(MediaMetadata.METADATA_KEY_ART, gray);
        }
        session.setMetadata(b.build());
    }

    private Bitmap grayArt(MediaMetadata m) {
        Bitmap src = m.getBitmap(MediaMetadata.METADATA_KEY_ART);
        if (src == null) src = m.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
        if (src == null) src = m.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON);
        if (src != null) {
            if (src == artSrc && artGray != null) return artGray;
            artSrc = src; artUriSrc = null;
            artGray = desaturate(src);
            return artGray;
        }
        String uri = m.getString(MediaMetadata.METADATA_KEY_ART_URI);
        if (uri == null) uri = m.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI);
        if (uri == null) uri = m.getString(MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI);
        if (uri == null) return null;
        if (uri.equals(artUriSrc) && artGray != null) return artGray;
        try {
            Bitmap bm = ImageDecoder.decodeBitmap(
                    ImageDecoder.createSource(getContentResolver(), Uri.parse(uri)),
                    (dec, info, s) -> dec.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE));
            artUriSrc = uri; artSrc = null;
            artGray = desaturate(bm);
            return artGray;
        } catch (Exception e) {
            return null;
        }
    }

    static Bitmap desaturate(Bitmap src) {
        if (src.getConfig() == Bitmap.Config.HARDWARE) src = src.copy(Bitmap.Config.ARGB_8888, false);
        int w = src.getWidth(), hgt = src.getHeight();
        float scale = Math.min(1f, 720f / Math.max(w, hgt));
        int ow = Math.max(1, Math.round(w * scale)), oh = Math.max(1, Math.round(hgt * scale));
        Bitmap out = Bitmap.createBitmap(ow, oh, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        ColorMatrix cm = new ColorMatrix();
        cm.setSaturation(0f);
        Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
        p.setColorFilter(new ColorMatrixColorFilter(cm));
        c.scale(scale, scale);
        c.drawBitmap(src, 0, 0, p);
        return out;
    }

    // ---------- playback state ----------

    private void pushState() {
        if (source == null || session == null) return;
        PlaybackState s = source.getPlaybackState();
        if (s == null) { session.setPlaybackState(null); return; }
        PlaybackState.Builder b = new PlaybackState.Builder()
                .setState(s.getState(), s.getPosition(), s.getPlaybackSpeed(), s.getLastPositionUpdateTime())
                .setActions(s.getActions())
                .setBufferedPosition(s.getBufferedPosition())
                .setActiveQueueItemId(s.getActiveQueueItemId())
                .setErrorMessage(s.getErrorMessage());
        if (s.getExtras() != null) b.setExtras(s.getExtras());
        List<PlaybackState.CustomAction> cas = s.getCustomActions();
        if (cas != null) {
            for (PlaybackState.CustomAction ca : cas) {
                b.addCustomAction(new PlaybackState.CustomAction.Builder(
                        ca.getAction(), ca.getName(), mapIcon(ca))
                        .setExtras(ca.getExtras()).build());
            }
        }
        session.setPlaybackState(b.build());
    }

    private int mapIcon(PlaybackState.CustomAction ca) {
        String res = "";
        try {
            Resources r = getPackageManager().getResourcesForApplication(source.getPackageName());
            res = r.getResourceEntryName(ca.getIcon());
        } catch (Exception ignored) { }
        String all = (res + " " + ca.getAction() + " " + ca.getName()).toLowerCase(Locale.ROOT);
        boolean on = res.toLowerCase(Locale.ROOT).matches(".*(fill|_on|selected|active|checked|solid|enabled).*");

        if (has(all, "dislike", "thumb_down", "thumbs_down", "thumbdown", "не подоба", "не нрав"))
            return on ? R.drawable.ic_thumb_down_filled : R.drawable.ic_thumb_down;
        if (has(all, "like", "thumb", "подоба", "нрав", "вподоб"))
            return on ? R.drawable.ic_thumb_up_filled : R.drawable.ic_thumb_up;
        if (has(all, "shuffle", "переміш", "перемеш", "випадков", "случайн"))
            return R.drawable.ic_shuffle;
        if (has(all, "repeat_one", "repeat one", "одн"))
            return R.drawable.ic_repeat_one;
        if (has(all, "repeat", "loop", "повтор"))
            return R.drawable.ic_repeat;
        if (has(all, "heart", "favo", "love", "улюбл", "избран", "library", "save", "бібліот"))
            return on ? R.drawable.ic_heart_filled : R.drawable.ic_heart;
        return R.drawable.ic_generic;
    }

    private static boolean has(String s, String... keys) {
        for (String k : keys) if (s.contains(k)) return true;
        return false;
    }

    // ---------- notification ----------

    private void post() {
        if (source == null || session == null || nm == null) return;
        PlaybackState s = source.getPlaybackState();
        if (s == null || s.getState() == PlaybackState.STATE_NONE || s.getState() == PlaybackState.STATE_STOPPED) {
            nm.cancel(NID);
            return;
        }
        MediaMetadata m = source.getMetadata();
        CharSequence title = m != null ? m.getText(MediaMetadata.METADATA_KEY_TITLE) : null;
        CharSequence artist = m != null ? m.getText(MediaMetadata.METADATA_KEY_ARTIST) : null;

        Notification.Builder nb = new Notification.Builder(this, CH)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(title)
                .setContentText(artist)
                .setLargeIcon(artGray)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setCategory(Notification.CATEGORY_TRANSPORT)
                .setShowWhen(false)
                .setOnlyAlertOnce(true)
                .setOngoing(isPlaying(source))
                .setStyle(new Notification.MediaStyle().setMediaSession(session.getSessionToken()));
        PendingIntent pi = source.getSessionActivity();
        if (pi != null) nb.setContentIntent(pi);
        try { nm.notify(NID, nb.build()); } catch (SecurityException ignored) { }
    }

    // ---------- hiding the original colored player ----------

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        maybeHide(sbn);
    }

    private void hideExisting() {
        try {
            StatusBarNotification[] all = getActiveNotifications();
            if (all != null) for (StatusBarNotification sbn : all) maybeHide(sbn);
        } catch (Exception ignored) { }
    }

    private void maybeHide(StatusBarNotification sbn) {
        if (!enabled() || !hideOriginal() || source == null) return;
        if (!sbn.getPackageName().equals(source.getPackageName())) return;
        if (!sbn.getNotification().extras.containsKey(Notification.EXTRA_MEDIA_SESSION)) return;
        try { snoozeNotification(sbn.getKey(), SNOOZE_MS); } catch (Exception ignored) { }
    }
}
