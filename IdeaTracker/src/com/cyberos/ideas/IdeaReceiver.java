package com.cyberos.ideas;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Lets ADB or any local agent drop ideas straight into ideas.json:
 *   adb shell am broadcast -a com.cyberos.ideas.ADD -n com.cyberos.ideas/.IdeaReceiver --es title "..." --es tag "App"
 */
public class IdeaReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        if (!"com.cyberos.ideas.ADD".equals(intent.getAction())) return;
        String title = intent.getStringExtra("title");
        String tag = intent.getStringExtra("tag");
        IdeaStore.add(context, title, tag);
    }
}
