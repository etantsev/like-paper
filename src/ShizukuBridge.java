package ru.tantsev.likepaper;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;
import android.widget.Toast;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import moe.shizuku.api.BinderContainer;

/** Minimal Shizuku v13 IPC. Receiving a binder never requests or grants access. */
public final class ShizukuBridge extends ContentProvider {
    static final String MANAGER = "moe.shizuku.privileged.api";
    static final String RELEASE = "https://github.com/thedjchi/Shizuku/releases/latest";
    private static volatile IBinder server;
    private static final AtomicBoolean busy = new AtomicBoolean();
    private static boolean revoking; // main thread only
    private static Client client; // accessed only by the single active request

    private static boolean trusted() {
        int uid = Binder.getCallingUid();
        return uid == 0 || uid == 2000; // root or adb shell
    }

    @Override public Bundle call(String method, String arg, Bundle extras) {
        if (!trusted() || !"sendBinder".equals(method) || extras == null) return null;
        extras.setClassLoader(BinderContainer.class.getClassLoader());
        Object box = extras.getParcelable("moe.shizuku.privileged.api.intent.extra.BINDER");
        if (!(box instanceof BinderContainer)) return null;
        server = ((BinderContainer) box).handle;
        return new Bundle();
    }

    static boolean running() {
        IBinder s = server;
        return s != null && s.isBinderAlive();
    }

    static boolean revoking() { return revoking; }

    static void request(Context context, boolean grant) {
        Context app = context.getApplicationContext();
        if (!busy.compareAndSet(false, true)) {
            Toast.makeText(app, R.string.shizuku_wait, Toast.LENGTH_SHORT).show();
            return;
        }
        if (!grant && !Mono.disable(app)) {
            busy.set(false);
            Main.refresh();
            Toast.makeText(app, R.string.restore_failed, Toast.LENGTH_LONG).show();
            return;
        }
        revoking = !grant;
        Main.refresh();
        new Thread(() -> {
            int message = grant ? R.string.shizuku_failed : R.string.revoke_failed;
            try {
                IBinder s = server;
                if (s != null && Mono.allowed(app) != grant) {
                    if (client == null || client.remote != s) {
                        Client next = new Client(s);
                        next.attach(app.getPackageName());
                        client = next;
                    }
                    if (!client.authorize()) message = R.string.shizuku_denied;
                    else if (server == s) client.permission(app, grant);
                }
            } catch (Exception ignored) { /* Stopped, incompatible or timed out. */ }
            int result = Mono.allowed(app) != grant ? message : grant ? R.string.shizuku_done : R.string.revoke_done;
            app.getMainExecutor().execute(() -> {
                revoking = false;
                busy.set(false);
                Main.refresh();
                Toast.makeText(app, result, Toast.LENGTH_LONG).show();
            });
        }, "grayscale-setup").start();
    }

    private static final class Client extends Binder {
        // Explicit AIDL method IDs; Binder adds FIRST_CALL_TRANSACTION.
        private static final int PROCESS = 7, REQUEST = 14, CHECK = 15, ATTACH = 17;
        private static final String CALLBACK = "moe.shizuku.server.IShizukuApplication";
        final IBinder remote;
        private volatile int sequence;
        private volatile CompletableFuture<Boolean> answer;

        Client(IBinder remote) { this.remote = remote; attachInterface(null, CALLBACK); }

        @Override protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) throws RemoteException {
            int id = code - FIRST_CALL_TRANSACTION;
            if (id != 1 && id != 2) return super.onTransact(code, data, reply, flags);
            if (!trusted()) return false;
            data.enforceInterface(CALLBACK);
            if (id == 2 && data.readInt() == sequence) {
                CompletableFuture<Boolean> pending = answer;
                Bundle result = data.readTypedObject(Bundle.CREATOR);
                if (pending != null) pending.complete(result != null && result.getBoolean("shizuku:request-permission-reply-allowed"));
            }
            return true;
        }

        private boolean invoke(int id, java.util.function.Consumer<Parcel> write) throws RemoteException {
            Parcel data = Parcel.obtain(), reply = Parcel.obtain();
            try {
                data.writeInterfaceToken("moe.shizuku.server.IShizukuService");
                write.accept(data);
                if (!remote.transact(FIRST_CALL_TRANSACTION + id, data, reply, 0)) throw new RemoteException();
                reply.readException();
                return id != CHECK || reply.readInt() != 0;
            } finally { data.recycle(); reply.recycle(); }
        }

        void attach(String pkg) throws RemoteException {
            Bundle args = new Bundle();
            args.putString("shizuku:attach-package-name", pkg);
            args.putInt("shizuku:attach-api-version", 13);
            invoke(ATTACH, p -> { p.writeStrongBinder(this); p.writeTypedObject(args, 0); });
        }

        boolean authorize() throws Exception {
            if (invoke(CHECK, p -> {})) return true;
            int code = ++sequence;
            answer = new CompletableFuture<>();
            try {
                invoke(REQUEST, p -> p.writeInt(code));
                return answer.get(60, TimeUnit.SECONDS) && invoke(CHECK, p -> {});
            } finally { answer = null; }
        }

        void permission(Context app, boolean grant) throws Exception {
            String user = Long.toString(android.os.Process.myUid() / 100000);
            invoke(PROCESS, p -> {
                p.writeStringArray(new String[]{"/system/bin/pm", grant ? "grant" : "revoke", "--user", user,
                    app.getPackageName(), "android.permission.WRITE_SECURE_SETTINGS"});
                p.writeStringArray(null);
                p.writeString(null);
            });
            for (int i = 0; i < 50 && Mono.allowed(app) != grant; i++) Thread.sleep(100);
        }
    }

    @Override public boolean onCreate() { return true; }
    @Override public String getType(Uri uri) { return null; }
    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) { return null; }
    @Override public Uri insert(Uri u, ContentValues v) { return null; }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
    @Override public int delete(Uri u, String s, String[] a) { return 0; }
}
