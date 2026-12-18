package moe.shizuku.api;

import android.os.*;

/** Wire name required by Shizuku's parcel: exactly one strong binder. */
public final class BinderContainer implements Parcelable {
    public final IBinder handle;
    private BinderContainer(Parcel in) { handle = in.readStrongBinder(); }
    public int describeContents() { return 0; }
    public void writeToParcel(Parcel out, int flags) { out.writeStrongBinder(handle); }
    public static final Creator<BinderContainer> CREATOR = new Creator<BinderContainer>() {
        public BinderContainer createFromParcel(Parcel in) { return new BinderContainer(in); }
        public BinderContainer[] newArray(int count) { return new BinderContainer[count]; }
    };
}
