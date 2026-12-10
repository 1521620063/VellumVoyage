package com.han.velumvoyage;

import android.Manifest;
import android.app.Activity;
import android.app.AlarmManager;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.time.LocalDate;
import java.util.List;

public class MainActivity extends Activity {

    private LinearLayout listBox;
    private TextView subtitle;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        listBox = findViewById(R.id.list);
        subtitle = findViewById(R.id.subtitle);
        findViewById(R.id.add).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showEdit(null);
            }
        });
        askForPermissions();
    }

    @Override
    protected void onResume() {
        super.onResume();
        Alarms.rescheduleAll(this);
        Widgets.refresh(this);
        render();
    }

    private void render() {
        List<Item> items = ItemStore.loadSorted(this);
        listBox.removeAllViews();

        LocalDate today = LocalDate.now();
        int due = 0;
        for (Item it : items) if (it.daysLeft() <= 0) due++;
        String head = today.getMonthValue() + "月" + today.getDayOfMonth() + "日 · ";
        if (items.isEmpty()) {
            head += "还没有事项";
        } else if (due == 0) {
            head += "今天没有要做的，歇着";
        } else {
            head += due + " 件该做了";
        }
        subtitle.setText(head);

        LayoutInflater inf = LayoutInflater.from(this);
        for (final Item it : items) {
            View row = inf.inflate(R.layout.item_row, listBox, false);
            TextView name = row.findViewById(R.id.name);
            TextView meta = row.findViewById(R.id.meta);
            final TextView status = row.findViewById(R.id.status);
            Button done = row.findViewById(R.id.done);

            name.setText(it.name);
            meta.setText(it.metaText());
            status.setText(it.statusText());
            int d = it.daysLeft();
            if (d < 0) {
                status.setTextColor(Color.parseColor("#E5484D"));
            } else if (d == 0) {
                status.setTextColor(Color.parseColor("#F5A623"));
            } else {
                status.setTextColor(Color.parseColor("#5B8C6E"));
            }

            done.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    ItemStore.markDone(MainActivity.this, it.id);
                    Toast.makeText(MainActivity.this, "已打卡：" + it.name, Toast.LENGTH_SHORT).show();
                    render();
                }
            });

            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showEdit(it);
                }
            });
            row.setOnLongClickListener(new View.OnLongClickListener() {
                @Override
                public boolean onLongClick(View v) {
                    showRowMenu(it);
                    return true;
                }
            });
            listBox.addView(row);
        }
    }

    private void showRowMenu(final Item it) {
        new AlertDialog.Builder(this)
                .setTitle(it.name)
                .setItems(new String[]{"编辑", "把上次完成改回今天", "删除"}, (dialog, which) -> {
                    if (which == 0) {
                        showEdit(it);
                    } else if (which == 1) {
                        ItemStore.markDone(MainActivity.this, it.id);
                        render();
                    } else {
                        new AlertDialog.Builder(MainActivity.this)
                                .setMessage("删除「" + it.name + "」？")
                                .setPositiveButton("删除", (d2, w2) -> {
                                    ItemStore.remove(MainActivity.this, it.id);
                                    render();
                                })
                                .setNegativeButton("取消", null)
                                .show();
                    }
                })
                .show();
    }

    private void showEdit(final Item editing) {
        int pad = dp(20);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad, dp(8), pad, 0);

        final EditText nameIn = new EditText(this);
        nameIn.setHint("名称，例如：浇水 · 3天组");
        nameIn.setInputType(InputType.TYPE_CLASS_TEXT);
        if (editing != null) nameIn.setText(editing.name);
        box.addView(nameIn);

        final EditText daysIn = new EditText(this);
        daysIn.setHint("隔几天一次，例如 3");
        daysIn.setInputType(InputType.TYPE_CLASS_NUMBER);
        daysIn.setText(String.valueOf(editing == null ? 7 : editing.intervalDays));
        box.addView(daysIn);

        final EditText timeIn = new EditText(this);
        timeIn.setHint("每天几点提醒，24 小时制，例如 19:00");
        timeIn.setInputType(InputType.TYPE_CLASS_DATETIME);
        timeIn.setText(editing == null ? "19:00"
                : String.format("%02d:%02d", editing.hour, editing.minute));
        box.addView(timeIn);

        TextView tip = new TextView(this);
        tip.setText("从你打卡的那天开始算，不是固定日期。晚浇一天，下次就整体往后挪一天。");
        tip.setTextSize(12);
        tip.setTextColor(Color.parseColor("#7C8B80"));
        tip.setPadding(0, dp(10), 0, 0);
        box.addView(tip);

        AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle(editing == null ? "添加一件事" : "编辑")
                .setView(box)
                .setPositiveButton("保存", null)
                .setNegativeButton("取消", null)
                .create();

        dlg.setOnShowListener(d -> dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String name = nameIn.getText().toString().trim();
            if (name.isEmpty()) {
                Toast.makeText(this, "给它起个名字", Toast.LENGTH_SHORT).show();
                return;
            }
            int days;
            try {
                days = Integer.parseInt(daysIn.getText().toString().trim());
            } catch (Exception e) {
                days = 0;
            }
            if (days < 1 || days > 365) {
                Toast.makeText(this, "天数填 1 到 365", Toast.LENGTH_SHORT).show();
                return;
            }
            int hour = 19, minute = 0;
            String t = timeIn.getText().toString().trim().replace("：", ":").replace(".", ":");
            try {
                String[] parts = t.split(":");
                hour = Integer.parseInt(parts[0].trim());
                if (parts.length > 1) minute = Integer.parseInt(parts[1].trim());
                if (hour < 0 || hour > 23 || minute < 0 || minute > 59) throw new Exception();
            } catch (Exception e) {
                Toast.makeText(this, "时间写成 19:00 这样", Toast.LENGTH_SHORT).show();
                return;
            }

            Item item = editing == null ? new Item() : editing;
            if (editing == null) {
                item.id = System.currentTimeMillis();
                item.lastDoneEpochDay = (int) LocalDate.now().toEpochDay();
            }
            item.name = name;
            item.intervalDays = days;
            item.hour = hour;
            item.minute = minute;

            ItemStore.upsert(this, item);
            dlg.dismiss();
            render();
        }));
        dlg.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        dlg.show();
    }

    private void askForPermissions() {
        if (Build.VERSION.SDK_INT >= 33) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
            }
        }
        if (Build.VERSION.SDK_INT >= 31) {
            AlarmManager am = (AlarmManager) getSystemService(Context.ALARM_SERVICE);
            if (am != null && !am.canScheduleExactAlarms()) {
                try {
                    Intent i = new Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                            Uri.parse("package:" + getPackageName()));
                    startActivity(i);
                } catch (Exception ignored) {
                }
            }
        }
    }

    private int dp(int v) {
        return Math.round(getResources().getDisplayMetrics().density * v);
    }
}