package com.mkapp.solardroid;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;

public class TermuxResultReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        Bundle r = intent.getBundleExtra("result");
        if (r == null) return;
        StringBuilder sb = new StringBuilder();
        sb.append(r.getString("stdout", "")).append(r.getString("stderr", ""));
        String error = r.getString("errmsg", "");
        if (error.length() > 0) sb.append("\n[Termux] ").append(error);
        int code = r.getInt("exitCode", -1);
        if (code != 0) sb.append("\n[saiu com código ").append(code).append("]");
        TerminalLog.deliver(intent.getIntExtra("requestId", 0), sb.toString());
    }
}
