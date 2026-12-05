package com.doubao.noswipe;

import android.app.Activity;
import android.os.Bundle;
import android.provider.Settings;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

/** LSPosed/Vector 管理器里的模块设置页：左滑切页总开关 */
public class SettingsActivity extends Activity {

    public static final String KEY = "doubao_noswipe_left_swipe";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle("NoSwipe");
        float d = getResources().getDisplayMetrics().density;
        int pad = (int) (24 * d);
        int sb = 0;
        int id = getResources().getIdentifier("status_bar_height", "dimen", "android");
        if (id > 0) sb = getResources().getDimensionPixelSize(id);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad + sb, pad, pad);
        root.setBackgroundColor(0xFFF3F3F3);

        TextView title = new TextView(this);
        title.setText("通知横滑");
        title.setTextSize(20);
        root.addView(title);

        TextView desc = new TextView(this);
        desc.setText("开：左滑通知卡片不删除，切到控制中心页。\n关：恢复系统原始行为，左滑直接删通知。\n改动即时生效，不需要重启界面。");
        desc.setTextSize(14);
        desc.setPadding(0, (int) (10 * d), 0, (int) (20 * d));
        root.addView(desc);

        Switch sw = new Switch(this);
        sw.setText("左滑不删除，改为切控制中心页");
        sw.setTextSize(16);
        sw.setChecked(read());
        sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                try {
                    Settings.Global.putInt(getContentResolver(), KEY, isChecked ? 1 : 0);
                } catch (Throwable t) {
                    Toast.makeText(SettingsActivity.this,
                            "没有写系统设置权限，开关存不下来", Toast.LENGTH_LONG).show();
                    buttonView.setChecked(!isChecked);
                }
            }
        });
        root.addView(sw, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        setContentView(root);
    }

    private boolean read() {
        try {
            return Settings.Global.getInt(getContentResolver(), KEY, 1) != 0;
        } catch (Throwable t) {
            return true;
        }
    }
}