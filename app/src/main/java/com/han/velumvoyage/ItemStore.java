package com.han.velumvoyage;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

public class ItemStore {

    private static final String PREF = "velumvoyage_store";
    private static final String KEY = "items";

    public static synchronized List<Item> load(Context c) {
        SharedPreferences sp = c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        String raw = sp.getString(KEY, null);
        List<Item> list = new ArrayList<>();
        if (raw == null) {
            list = seed();
            save(c, list);
            return list;
        }
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                list.add(Item.fromJson(arr.getJSONObject(i)));
            }
        } catch (Exception ignored) {
        }
        return list;
    }

    public static synchronized void save(Context c, List<Item> list) {
        JSONArray arr = new JSONArray();
        for (Item it : list) arr.put(it.toJson());
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .edit().putString(KEY, arr.toString()).apply();
    }

    public static List<Item> loadSorted(Context c) {
        List<Item> list = load(c);
        Collections.sort(list, new Comparator<Item>() {
            @Override
            public int compare(Item a, Item b) {
                int r = Integer.compare(a.daysLeft(), b.daysLeft());
                if (r != 0) return r;
                return a.name.compareTo(b.name);
            }
        });
        return list;
    }

    public static Item byId(Context c, long id) {
        for (Item it : load(c)) if (it.id == id) return it;
        return null;
    }

    /** 打卡：把"上次完成日"设成今天，下次自动从今天往后推 intervalDays 天 */
    public static synchronized void markDone(Context c, long id) {
        List<Item> list = load(c);
        for (Item it : list) {
            if (it.id == id) {
                it.lastDoneEpochDay = (int) LocalDate.now().toEpochDay();
                break;
            }
        }
        save(c, list);
        Alarms.rescheduleAll(c);
        Widgets.refresh(c);
    }

    public static synchronized void upsert(Context c, Item item) {
        List<Item> list = load(c);
        boolean replaced = false;
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id == item.id) {
                list.set(i, item);
                replaced = true;
                break;
            }
        }
        if (!replaced) list.add(item);
        save(c, list);
        Alarms.rescheduleAll(c);
        Widgets.refresh(c);
    }

    public static synchronized void remove(Context c, long id) {
        List<Item> list = load(c);
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id == id) {
                list.remove(i);
                break;
            }
        }
        save(c, list);
        Alarms.cancelAll(c);
        Alarms.rescheduleAll(c);
        Widgets.refresh(c);
    }

    private static List<Item> seed() {
        List<Item> l = new ArrayList<>();
        l.add(new Item(1, "浇水 · 3天组", 3, 19, 0));
        l.add(new Item(2, "喂凤尾鱼", 5, 19, 0));
        l.add(new Item(3, "浇水 · 7天组", 7, 19, 0));
        l.add(new Item(4, "给鱼换水", 7, 19, 30));
        l.add(new Item(5, "浇水 · 14天组", 14, 19, 0));
        l.add(new Item(6, "浇水 · 20天组", 20, 19, 0));
        return l;
    }
}