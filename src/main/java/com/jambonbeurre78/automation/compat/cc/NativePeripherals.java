package com.jambonbeurre78.automation.compat.cc;

import com.jambonbeurre78.automation.io.Peripherals;
import dan200.computercraft.api.lua.IArguments;
import dan200.computercraft.api.lua.ILuaContext;
import dan200.computercraft.api.lua.LuaFunction;
import dan200.computercraft.api.lua.MethodResult;
import dan200.computercraft.api.lua.ObjectArguments;
import dan200.computercraft.api.peripheral.IComputerAccess;
import dan200.computercraft.api.peripheral.IDynamicPeripheral;
import dan200.computercraft.api.peripheral.IPeripheral;
import dan200.computercraft.api.peripheral.PeripheralCapability;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Reads the peripherals of blocks without a computer: dynamic ones (Mekanism) by their method table, annotated ones (MDG...) by reflection. */
public final class NativePeripherals implements Peripherals.Access {
    private static final IComputerAccess ACCESS = (IComputerAccess) Proxy.newProxyInstance(NativePeripherals.class.getClassLoader(),
            new Class<?>[]{IComputerAccess.class}, (p, m, a) -> defaultOf(m.getReturnType()));
    /** Runs "main thread" tasks at once: we are on the server thread already. */
    private static final ILuaContext CONTEXT = new ILuaContext() {
        @Override
        public long issueMainThreadTask(dan200.computercraft.api.lua.LuaTask task) throws dan200.computercraft.api.lua.LuaException {
            task.execute();
            return 0;
        }

        @Override
        public MethodResult executeMainThreadTask(dan200.computercraft.api.lua.LuaTask task) throws dan200.computercraft.api.lua.LuaException {
            return MethodResult.of(task.execute());
        }
    };

    private static Object defaultOf(Class<?> t) {
        if (t == boolean.class) return false;
        if (t == long.class) return 0L;
        if (t == int.class) return 0;
        if (t == double.class) return 0d;
        return null;
    }

    private static IPeripheral find(Level level, BlockPos pos, Direction side) {
        if (!level.hasChunkAt(pos)) return null;
        IPeripheral p = level.getCapability(PeripheralCapability.get(), pos, side);
        return p != null ? p : level.getCapability(PeripheralCapability.get(), pos, null);
    }

    @Override
    public String type(Level level, BlockPos target, Direction side) {
        IPeripheral p = find(level, target, side);
        return p == null ? null : p.getType();
    }

    @Override
    public List<String> methods(Level level, BlockPos target, Direction side) {
        IPeripheral p = find(level, target, side);
        List<String> out = new ArrayList<>();
        if (p == null) return out;
        if (p instanceof IDynamicPeripheral d) {
            for (String n : d.getMethodNames()) out.add(n);
        } else {
            for (Method m : p.getClass().getMethods())
                if (m.isAnnotationPresent(LuaFunction.class)) {
                    String[] names = m.getAnnotation(LuaFunction.class).value();
                    if (names.length == 0) out.add(m.getName());
                    else for (String n : names) out.add(n);
                }
        }
        java.util.Collections.sort(out);
        return out;
    }

    @Override
    public Object call(Level level, BlockPos target, Direction side, String method, Object... args) {
        IPeripheral p = find(level, target, side);
        if (p == null) return null;
        String[] path = method.split("\\.");
        try {
            Object v = invoke(p, path[0], args);
            for (int i = 1; i < path.length; i++) v = v instanceof Map<?, ?> m ? m.get(path[i]) : null;
            return v;
        } catch (Throwable t) {
            org.slf4j.LoggerFactory.getLogger("mcautomation").warn("peripheral call {} failed", method, t);
            return null;
        }
    }

    private static Object invoke(IPeripheral p, String name, Object[] args) throws Exception {
        if (p instanceof IDynamicPeripheral d) {
            String[] names = d.getMethodNames();
            for (int i = 0; i < names.length; i++)
                if (names[i].equals(name)) {
                    IArguments a = new ObjectArguments(args);
                    MethodResult r = d.callMethod(ACCESS, CONTEXT, i, a);
                    Object[] res = r == null ? null : r.getResult();
                    return res == null || res.length == 0 ? null : res[0];
                }
            return null;
        }
        for (Method m : p.getClass().getMethods()) {
            LuaFunction f = m.getAnnotation(LuaFunction.class);
            if (f == null) continue;
            boolean match = f.value().length == 0 ? m.getName().equals(name) : java.util.Arrays.asList(f.value()).contains(name);
            if (!match || m.getParameterCount() != args.length) continue;
            Object[] conv = new Object[args.length];
            for (int i = 0; i < args.length; i++) conv[i] = convert(args[i], m.getParameterTypes()[i]);
            Object r = m.invoke(p, conv);
            if (r instanceof MethodResult mr) {
                Object[] res = mr.getResult();
                return res == null || res.length == 0 ? null : res[0];
            }
            return r;
        }
        return null;
    }

    private static Object convert(Object v, Class<?> t) {
        if (v instanceof Number n) {
            if (t == int.class || t == Integer.class) return n.intValue();
            if (t == long.class || t == Long.class) return n.longValue();
            if (t == double.class || t == Double.class) return n.doubleValue();
            if (t == float.class || t == Float.class) return n.floatValue();
        }
        return v;
    }
}
