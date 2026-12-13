package app.nestkeep.inventory;

import android.Manifest;
import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.util.Log;
import org.json.JSONArray;
import org.json.JSONObject;
import java.time.LocalDate;
import java.time.ZoneId;

public final class ReminderReceiver extends BroadcastReceiver {
    static final String CHANNEL = "inventory-expiry";
    private static final String ALARM_ACTION = "app.nestkeep.inventory.DELIVER_EXPIRY_REMINDERS";
    private static final int ALARM_ID = 91;
    private static final int TEST_ID = 92;

    public static void channel(Context context) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel(
            CHANNEL, "Expiry reminders", NotificationManager.IMPORTANCE_DEFAULT));
    }

    static boolean canNotify(Context context) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (Build.VERSION.SDK_INT >= 33
            && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return false;
        }
        NotificationChannel channel = manager.getNotificationChannel(CHANNEL);
        return manager.areNotificationsEnabled()
            && (channel == null || channel.getImportance() != NotificationManager.IMPORTANCE_NONE);
    }

    private static SharedPreferences deliveries(Context context) {
        return context.getSharedPreferences("delivered-reminders", Context.MODE_PRIVATE);
    }

    private static String token(JSONObject item) {
        return item.opt("id") + ":" + item.optString("expiry") + ":" + item.optString("reminder")
            + ":" + item.optString("snoozeUntil");
    }

    private static long dueTime(JSONObject item, ZoneId zone) {
        String snooze = item.optString("snoozeUntil");
        LocalDate day = Rules.validDate(snooze) ? LocalDate.parse(snooze)
            : LocalDate.parse(item.optString("expiry")).minusDays(Rules.reminderDays(item.optString("reminder")));
        return day.atTime(9, 0).atZone(zone).toInstant().toEpochMilli();
    }

    private static boolean enabled(JSONObject item) {
        return Rules.validDate(item.optString("expiry")) && !item.optBoolean("reminderDismissed")
            && !item.optString("reminder", "None").equals("None");
    }

    private static PendingIntent alarmIntent(Context context) {
        return PendingIntent.getBroadcast(context, ALARM_ID,
            new Intent(context, ReminderReceiver.class).setAction(ALARM_ACTION),
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static PendingIntent openReminders(Context context) {
        Intent open = new Intent(context, MainActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra("showReminders", true);
        return PendingIntent.getActivity(context, 0, open,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static Notification notification(Context context, String title, String body) {
        return new Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_nestkeep).setContentTitle(title).setContentText(body)
            .setContentIntent(openReminders(context)).setAutoCancel(true)
            .setVisibility(Notification.VISIBILITY_PRIVATE).build();
    }

    static boolean postTest(Context context) {
        channel(context);
        if (!canNotify(context)) return false;
        try {
            context.getSystemService(NotificationManager.class).notify("test", TEST_ID,
                notification(context, "Shelf Check test notification", "Tap to open your expiry reminders."));
            return true;
        } catch (SecurityException error) {
            return false;
        }
    }

    public static synchronized void schedule(Context context) {
        try {
            AlarmManager alarms = context.getSystemService(AlarmManager.class);
            // Cancel the matching alarm from version 0.1.0 when upgrading.
            PendingIntent previous = PendingIntent.getBroadcast(context, ALARM_ID,
                new Intent(context, ReminderReceiver.class),
                PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
            if (previous != null) {
                alarms.cancel(previous);
                previous.cancel();
            }
            PendingIntent pending = alarmIntent(context);
            if (!canNotify(context)) {
                alarms.cancel(pending);
                return;
            }
            JSONArray items = new JSONObject(new InventoryStore(context).load()).getJSONArray("items");
            SharedPreferences sent = deliveries(context);
            ZoneId zone = ZoneId.systemDefault();
            long next = Long.MAX_VALUE;
            for (int index = 0; index < items.length(); index++) {
                JSONObject item = items.getJSONObject(index);
                if (enabled(item) && !sent.getBoolean(token(item), false)) {
                    next = Math.min(next, dueTime(item, zone));
                }
            }
            if (next == Long.MAX_VALUE) alarms.cancel(pending);
            else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,
                Math.max(System.currentTimeMillis() + 1000, next), pending);
        } catch (Exception error) {
            Log.w("ShelfCheck", "Could not schedule expiry reminders", error);
        }
    }

    @Override public void onReceive(Context context, Intent intent) {
        if (!ALARM_ACTION.equals(intent.getAction())) {
            schedule(context);
            return;
        }
        if (!canNotify(context)) return;
        try {
            JSONArray items = new JSONObject(new InventoryStore(context).load()).getJSONArray("items");
            SharedPreferences sent = deliveries(context);
            NotificationManager manager = context.getSystemService(NotificationManager.class);
            ZoneId zone = ZoneId.systemDefault();
            long now = System.currentTimeMillis();
            for (int index = 0; index < items.length(); index++) {
                JSONObject item = items.getJSONObject(index);
                String key = token(item);
                if (!enabled(item) || sent.getBoolean(key, false) || dueTime(item, zone) > now) continue;
                manager.notify(key, ALARM_ID, notification(context, item.optString("name") + " · expiry reminder",
                    "Expires " + item.optString("expiry") + ". Tap to review your inventory."));
                sent.edit().putBoolean(key, true).apply();
            }
        } catch (Exception error) {
            Log.w("ShelfCheck", "Could not deliver expiry reminders", error);
        }
        schedule(context);
    }
}
