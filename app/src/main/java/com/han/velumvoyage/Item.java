package com.han.velumvoyage;

import org.json.JSONObject;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * 一件事：每隔 intervalDays 天做一次，计时起点是"上次真正完成的那天"。
 */
public class Item {

    public long id;
    public String name = "";
    public int intervalDays = 7;
    public int lastDoneEpochDay;
    public int hour = 19;
    public int minute = 0;

    public Item() {
        this.lastDoneEpochDay = (int) LocalDate.now().toEpochDay();
    }

    public Item(long id, String name, int intervalDays, int hour, int minute) {
        this.id = id;
        this.name = name;
        this.intervalDays = intervalDays;
        this.hour = hour;
        this.minute = minute;
        this.lastDoneEpochDay = (int) LocalDate.now().toEpochDay();
    }

    public LocalDate lastDone() {
        return LocalDate.ofEpochDay(lastDoneEpochDay);
    }

    public LocalDate nextDue() {
        return LocalDate.ofEpochDay(lastDoneEpochDay).plusDays(intervalDays);
    }

    /** 距离下次还差几天：负数=已逾期，0=今天该做 */
    public int daysLeft() {
        long today = LocalDate.now().toEpochDay();
        return (int) (nextDue().toEpochDay() - today);
    }

    public long nextDueMillis() {
        LocalDateTime dt = nextDue().atTime(hour, minute);
        return dt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }

    public String statusText() {
        int d = daysLeft();
        if (d < 0) return "逾期 " + (-d) + " 天";
        if (d == 0) return "今天要浇/喂";
        if (d == 1) return "明天";
        return d + " 天后";
    }

    public String metaText() {
        return "每 " + intervalDays + " 天 · 上次 " + (lastDone().getMonthValue()) + "月"
                + lastDone().getDayOfMonth() + "日 · 下次 " + (nextDue().getMonthValue()) + "月"
                + nextDue().getDayOfMonth() + "日";
    }

    public JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("id", id);
            o.put("name", name);
            o.put("intervalDays", intervalDays);
            o.put("lastDoneEpochDay", lastDoneEpochDay);
            o.put("hour", hour);
            o.put("minute", minute);
        } catch (Exception ignored) {
        }
        return o;
    }

    public static Item fromJson(JSONObject o) {
        Item it = new Item();
        it.id = o.optLong("id", System.currentTimeMillis());
        it.name = o.optString("name", "未命名");
        it.intervalDays = o.optInt("intervalDays", 7);
        it.lastDoneEpochDay = o.optInt("lastDoneEpochDay", (int) LocalDate.now().toEpochDay());
        it.hour = o.optInt("hour", 19);
        it.minute = o.optInt("minute", 0);
        return it;
    }
}