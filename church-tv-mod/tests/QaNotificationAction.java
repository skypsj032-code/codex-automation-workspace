import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.UiAutomation;
import android.graphics.Rect;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

/** Locate a SystemUI action while its notification is updating once per second. */
public final class QaNotificationAction {
    public static void main(String[] args) throws ReflectiveOperationException {
        Class<?> wrapper = Class.forName("com.android.uiautomator.core.UiAutomationShellWrapper");
        Object shell = wrapper.getConstructor().newInstance();
        wrapper.getMethod("connect").invoke(shell);
        try {
            UiAutomation automation = (UiAutomation) wrapper.getMethod("getUiAutomation").invoke(shell);
            AccessibilityServiceInfo info = automation.getServiceInfo();
            info.flags |= AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;
            automation.setServiceInfo(info);
            for (int attempt = 0; attempt < 8; attempt++) {
                for (AccessibilityWindowInfo window : automation.getWindows()) {
                    Rect target = find(window.getRoot(), args[0]);
                    if (target != null) {
                        System.out.println(target.centerX() + " " + target.centerY());
                        return;
                    }
                }
                SystemClock.sleep(150);
            }
        } finally {
            wrapper.getMethod("disconnect").invoke(shell);
        }
    }

    private static Rect find(AccessibilityNodeInfo node, String label) {
        if (node == null) return null;
        if (node.isVisibleToUser() && "com.android.systemui".equals(String.valueOf(node.getPackageName())) &&
                (label.equals(String.valueOf(node.getText())) ||
                 label.equals(String.valueOf(node.getContentDescription())))) {
            Rect bounds = new Rect();
            node.getBoundsInScreen(bounds);
            if (!bounds.isEmpty()) return bounds;
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            Rect found = find(node.getChild(i), label);
            if (found != null) return found;
        }
        return null;
    }
}
