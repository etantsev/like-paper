package ru.tantsev.likepaper;

import android.app.*;
import android.content.Intent;
import android.os.*;
import io.github.muntashirakon.adb.AbsAdbConnectionManager;
import io.github.muntashirakon.adb.AdbStream;
import io.github.muntashirakon.adb.android.AdbMdns;
import java.math.BigInteger;
import java.security.*;
import java.security.cert.X509Certificate;
import java.util.Date;
import java.util.concurrent.*;
import javax.security.auth.x500.X500Principal;
import org.bouncycastle.x509.X509V3CertificateGenerator;

public final class Pair extends Service {
    private static final String CHANNEL = "pairing";
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private NotificationManager nm;
    private boolean started, busy;
    private volatile boolean finished;
    private String session;
    @Override public IBinder onBind(Intent intent) { return null; }

    private Notification.Builder note(String message) {
        return new Notification.Builder(this, CHANNEL).setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentTitle(getString(R.string.pair_notif_title)).setContentText(message)
            .setStyle(new Notification.BigTextStyle().bigText(message)).setVisibility(Notification.VISIBILITY_SECRET);
    }

    private void prompt(String text) {
        PendingIntent reply = PendingIntent.getService(this, 5, new Intent(this, Pair.class).setAction(session),
            PendingIntent.FLAG_MUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        RemoteInput input = new RemoteInput.Builder("code").setLabel(getString(R.string.pair_code_label)).build();
        startForeground(5, note(text).setOngoing(true).addAction(new Notification.Action.Builder(
            android.R.drawable.ic_menu_send,getString(R.string.pair_enter_code),reply).addRemoteInput(input).setAuthenticationRequired(true).build()).build());
    }

    @Override public int onStartCommand(Intent intent,int flags,int id) {
        if (intent == null) { stopSelf(); return START_NOT_STICKY; }
        if (!started) {
            if (intent.getAction()!=null) { stopSelf(); return START_NOT_STICKY; }
            started = true;
            nm = getSystemService(NotificationManager.class);
            nm.createNotificationChannel(new NotificationChannel(CHANNEL,getString(R.string.pair_channel),NotificationManager.IMPORTANCE_HIGH));
            nm.cancel(6);
            session = java.util.UUID.randomUUID().toString();
            prompt(getString(R.string.pair_open_settings));
            handler.postDelayed(() -> finish(getString(R.string.pair_expired)),145000);
        } else if (!busy && session.equals(intent.getAction())) {
            Bundle result = RemoteInput.getResultsFromIntent(intent);
            String code = result == null ? "" : result.getCharSequence("code","").toString().trim();
            if (!code.matches("[0-9]{6}")) prompt(getString(R.string.pair_need_six));
            else {
                busy = true;
                nm.notify(5,note(getString(R.string.pair_connecting)).setOngoing(true).build());
                worker.execute(() -> runPairing(code));
            }
        }
        return START_NOT_STICKY;
    }

    private int port(String type) throws Exception {
        ArrayBlockingQueue<Integer> found = new ArrayBlockingQueue<>(1);
        AdbMdns mdns = new AdbMdns(this,type,(host,port) -> {
            if (host != null && port > 0) found.offer(port);
        });
        mdns.start();
        try {
            Integer p = found.poll(12,TimeUnit.SECONDS);
            if (p == null || finished) throw new InterruptedException();
            return p;
        } finally { mdns.stop(); }
    }

    private void runPairing(String code) {
        String failure = getString(R.string.pair_key_failed);
        try (Client client = new Client()) {
            failure = getString(R.string.pair_port_failed);
            int pairing = port(AdbMdns.SERVICE_TYPE_TLS_PAIRING);
            failure = getString(R.string.pair_failed);
            if (!client.pair("127.0.0.1",pairing,code) || finished) throw new IllegalStateException();
            failure = getString(R.string.pair_connect_failed);
            int connect = port(AdbMdns.SERVICE_TYPE_TLS_CONNECT);
            if (!client.connect("127.0.0.1",connect) || finished) throw new IllegalStateException();
            failure = getString(R.string.pair_grant_failed);
            try (AdbStream stream = client.openStream("shell:pm grant ru.tantsev.likepaper android.permission.WRITE_SECURE_SETTINGS")) {
                for (int i=0; i<80 && !finished && !Mono.allowed(this); i++) Thread.sleep(100);
            }
        } catch (Exception | LinkageError ignored) { /* Never log pairing inputs. */ }
        String message = Mono.allowed(this) ? getString(R.string.pair_granted) : failure;
        handler.post(() -> finish(message));
    }

    private void finish(String message) {
        if (finished) return;
        finished = true;
        stopForeground(STOP_FOREGROUND_REMOVE);
        nm.notify(6,note(message + ". " + getString(R.string.pair_cleanup)).build());
        stopSelf();
    }
    @Override public void onDestroy() {
        finished = true;
        handler.removeCallbacksAndMessages(null);
        worker.shutdownNow();
        super.onDestroy();
    }
    @Override public void onTimeout(int startId) { finish(getString(R.string.pair_timeout)); }

    // libadb caches its TLS context, so reuse the same in-memory identity within this process.
    private static final class Client extends AbsAdbConnectionManager {
        static KeyPair keys;
        static X509Certificate cert;
        Client() throws Exception {
            setApi(Build.VERSION.SDK_INT);
            setTimeout(10,TimeUnit.SECONDS);
            setThrowOnUnauthorised(true);
            if (cert != null) return;
            KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA");
            gen.initialize(2048);
            keys = gen.generateKeyPair();
            X509V3CertificateGenerator builder = new X509V3CertificateGenerator();
            X500Principal name = new X500Principal("CN=like-paper");
            builder.setIssuerDN(name);
            builder.setSubjectDN(name);
            builder.setPublicKey(keys.getPublic());
            builder.setSerialNumber(BigInteger.ONE);
            builder.setNotBefore(new Date(System.currentTimeMillis()-60000));
            builder.setNotAfter(new Date(System.currentTimeMillis()+86400000));
            builder.setSignatureAlgorithm("SHA256withRSA");
            cert = builder.generate(keys.getPrivate());
        }
        protected PrivateKey getPrivateKey() { return keys.getPrivate(); }
        protected X509Certificate getCertificate() { return cert; }
        protected String getDeviceName() { return "like-paper"; }
    }
}
