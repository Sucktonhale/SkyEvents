package dev.skyevents;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/**
 * Opens a screen. In 26.x Minecraft.setScreen() is gone from the Minecraft class (it moved to another object),
 * so the object that has a public setScreen(Screen) is looked up once by reflection: Minecraft itself, its public
 * fields, or the result of a public no-argument getter that returns such an object.
 * If the key does nothing, look for the log line "setScreen not found".
 */
final class ScreenOpener {
    private ScreenOpener() {}

    private static Object target;
    private static Method method;
    private static boolean searched;

    static void open(Minecraft mc, Screen screen) {
        if (!searched) {
            searched = true;
            find(mc);
        }
        if (method == null) {
            SkyEventsClient.LOGGER.error("setScreen not found: cannot open the Sky Events settings");
            return;
        }
        try {
            method.invoke(target, screen);
        } catch (ReflectiveOperationException | RuntimeException e) {
            SkyEventsClient.LOGGER.error("Could not open the settings screen", e);
        }
    }

    private static Method findSetScreen(Class<?> c) {
        for (Method m : c.getMethods()) {
            if (m.getName().equals("setScreen") && m.getParameterCount() == 1
                    && !Modifier.isStatic(m.getModifiers())
                    && m.getParameterTypes()[0].isAssignableFrom(Screen.class)) {
                return m;
            }
        }
        return null;
    }

    private static void find(Minecraft mc) {
        List<Object> candidates = new ArrayList<>();
        candidates.add(mc);
        for (Field f : mc.getClass().getFields()) {
            if (Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive()) continue;
            try {
                Object v = f.get(mc);
                if (v != null) candidates.add(v);
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                // skip
            }
        }
        for (Method g : mc.getClass().getMethods()) {
            // only getters whose return type has setScreen are called: nothing else is touched
            if (g.getParameterCount() != 0 || Modifier.isStatic(g.getModifiers()) || g.getReturnType().isPrimitive()) continue;
            if (findSetScreen(g.getReturnType()) == null) continue;
            try {
                Object v = g.invoke(mc);
                if (v != null) candidates.add(v);
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                // skip
            }
        }
        for (Object o : candidates) {
            Method m = findSetScreen(o.getClass());
            if (m != null) {
                target = o;
                method = m;
                SkyEventsClient.LOGGER.info("setScreen found: {}.{}", o.getClass().getName(), m.getName());
                return;
            }
        }
    }
}
