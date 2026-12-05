package com.doubao.noswipe;

import android.content.ContentResolver;
import android.provider.Settings;
import android.view.View;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * 通知行左滑不删除，改为切换到控制中心页（复刻 MIUI14 的左滑切页）。
 *
 * 实测调用链（K90U / HyperOS 4.0.8.0）：
 *   NotificationStackScrollLayout.onTouchEvent -> MiuiNotificationSwipeHelper.onTouchEvent
 *     -> dismissChild(View, vel, dismissImmediately)
 *     -> superDismissChild -> SwipeHelper.dismissChild(7 参) -> onChildDismissed
 *
 * 判定条件：非程序化清除（imm=false）且 mIsSwiping=true 且左向位移/速度够大。
 * 开关存在 Settings.Global 里，由管理器模块设置页写入。
 */
public class MainHook implements IXposedHookLoadPackage {

    private static final String TAG = "NoSwipe: ";

    private static final String CLS_NOTIF_SWIPE =
            "com.android.systemui.statusbar.notification.stack.NotificationSwipeHelper";
    private static final String CLS_EXPAND_INTERACTOR =
            "com.android.systemui.shade.ShadeExpansionInteractor";
    private static final String CLS_PANEL_INJECTOR =
            "com.android.systemui.shade.NotificationPanelViewControllerInjector";

    private static final float LEFT_TX = -60f;
    private static final float LEFT_VEL = -300f;

    private static volatile Object sSwitchController;
    private static volatile ContentResolver sCr;

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) throws Throwable {
        if (!"com.android.systemui".equals(lpparam.packageName)) return;
        ClassLoader cl = lpparam.classLoader;

        hookGrabController(cl);
        hookDismissChild(cl);

        XposedBridge.log(TAG + "loaded, enabled=" + isEnabled());
    }

    private void hookGrabController(ClassLoader cl) {
        String[] classes = {CLS_EXPAND_INTERACTOR, CLS_PANEL_INJECTOR};
        for (final String name : classes) {
            try {
                Class<?> c = XposedHelpers.findClass(name, cl);
                XposedBridge.hookAllConstructors(c, new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (sSwitchController != null || param.args == null) return;
                        for (Object a : param.args) {
                            if (a != null && a.getClass().getName().contains("ShadeSwitchController")) {
                                sSwitchController = a;
                                XposedBridge.log(TAG + "controller captured: " + a.getClass().getName());
                                return;
                            }
                        }
                    }
                });
            } catch (Throwable t) {
                XposedBridge.log(TAG + "skip ctor " + name + " : " + t);
            }
        }
    }

    private void hookDismissChild(ClassLoader cl) {
        try {
            XposedHelpers.findAndHookMethod(CLS_NOTIF_SWIPE, cl, "dismissChild",
                    View.class, float.class, boolean.class,
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            View v = (View) param.args[0];
                            float vel = (Float) param.args[1];
                            boolean immediately = (Boolean) param.args[2];
                            if (v == null) return;
                            if (immediately) return;
                            if (!(v.getTranslationX() < LEFT_TX || vel < LEFT_VEL)) return;
                            if (!fieldBool(param.thisObject, "mIsSwiping")) return;

                            boolean on = isEnabled();
                            XposedBridge.log(TAG + "left swipe tx=" + v.getTranslationX()
                                    + " vel=" + vel + " enabled=" + on);
                            if (!on) return;

                            param.setResult(null);
                            snapBack(param.thisObject, v);
                            switchToCc();
                        }
                    });
            XposedBridge.log(TAG + "hooked NotificationSwipeHelper#dismissChild");
        } catch (Throwable t) {
            XposedBridge.log(TAG + "skip dismissChild : " + t);
        }
    }

    private static boolean fieldBool(Object o, String name) {
        try {
            Object v = XposedHelpers.getObjectField(o, name);
            return v instanceof Boolean && (Boolean) v;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 管理器里的开关；读不到就按开启处理 */
    private static boolean isEnabled() {
        try {
            if (sCr == null) {
                Class<?> at = XposedHelpers.findClass("android.app.ActivityThread", null);
                Object app = XposedHelpers.callStaticMethod(at, "currentApplication");
                if (app == null) return true;
                sCr = ((android.content.Context) app).getContentResolver();
            }
            return Settings.Global.getInt(sCr, SettingsActivity.KEY, 1) != 0;
        } catch (Throwable t) {
            return true;
        }
    }

    private void snapBack(Object helper, View v) {
        try {
            XposedHelpers.callMethod(helper, "snapClosed", v, 0f);
        } catch (Throwable t1) {
            try {
                XposedHelpers.callMethod(helper, "snapChild", v, 0f, 0f);
            } catch (Throwable t2) {
                XposedBridge.log(TAG + "snapBack fail : " + t2);
            }
        }
    }

    private void switchToCc() {
        Object c = sSwitchController;
        if (c == null) {
            XposedBridge.log(TAG + "no controller");
            return;
        }
        try {
            XposedHelpers.callMethod(c, "switchToControlCenter");
            XposedBridge.log(TAG + "switchToControlCenter()");
        } catch (Throwable t) {
            XposedBridge.log(TAG + "switch fail : " + t);
        }
    }
}