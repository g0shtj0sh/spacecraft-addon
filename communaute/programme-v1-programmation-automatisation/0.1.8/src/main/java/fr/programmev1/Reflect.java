package fr.programmev1;

import java.lang.reflect.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Reflection isolates the experimental adapter from private SpaceCraft implementation and version changes. */
final class Reflect {
    private Reflect() {}
    static Class<?> type(String name) {
        try { return Class.forName(name); } catch (ClassNotFoundException ex) { throw new IllegalStateException(name, ex); }
    }
    static boolean is(Object value,String name) { return value!=null && type(name).isInstance(value); }
    static Object field(String className, String name) {
        try { return type(className).getField(name).get(null); } catch (ReflectiveOperationException e) { throw new IllegalStateException(className+"."+name,e); }
    }
    static Object call(Object target, String name, Object... args) {
        Objects.requireNonNull(target, name);
        return invoke(target.getClass(), target, name, args);
    }
    static Object stat(String clazz,String name,Object... args) {return invoke(type(clazz),null,name,args);}
    private record Key(Class<?> cls, String method, boolean stat, List<Class<?>> args) {}
    private static final Map<Key,Method> CACHE=new ConcurrentHashMap<>();
    private static Class<?> box(Class<?> c) {
        if (!c.isPrimitive()) return c;
        if (c==boolean.class) return Boolean.class;
        if (c==int.class) return Integer.class;
        if (c==long.class) return Long.class;
        if (c==float.class) return Float.class;
        if (c==double.class) return Double.class;
        if (c==byte.class) return Byte.class;
        if (c==short.class) return Short.class;
        if (c==char.class) return Character.class;
        return Void.class;
    }
    private static boolean fits(Class<?>[] parameters,Object[] args) {
        if (parameters.length!=args.length) return false;
        for (int i=0;i<parameters.length;i++)
            if (args[i]==null ? parameters[i].isPrimitive() : !box(parameters[i]).isInstance(args[i])) return false;
        return true;
    }
    private static int score(Class<?>[] parameters,Object[] args) {
        int n=0; for(int i=0;i<args.length;i++) if(args[i]!=null && box(parameters[i])==args[i].getClass()) n+=4;
        return n;
    }
    private static Object invoke(Class<?> cls,Object target,String name,Object[] args) {
        try {
            Key key=new Key(cls,name,target==null,Arrays.stream(args).map(a->a==null?Void.class:a.getClass()).toList());
            Method m=CACHE.computeIfAbsent(key,k -> {
                List<Method> possible=Arrays.stream(cls.getMethods())
                    .filter(x->x.getName().equals(name) && Modifier.isStatic(x.getModifiers())==(target==null))
                    .filter(x->fits(x.getParameterTypes(),args))
                    .sorted(Comparator.<Method>comparingInt(x->score(x.getParameterTypes(),args)).reversed()
                        .thenComparing(Method::isBridge).thenComparing(x->!Modifier.isPublic(x.getDeclaringClass().getModifiers())))
                    .toList();
                if (possible.isEmpty()) throw new IllegalStateException("API missing: "+cls.getName()+"."+name);
                Method found=possible.get(0);
                if (!Modifier.isPublic(found.getDeclaringClass().getModifiers())) {
                    // Public interfaces may have implementations in non-public classes.
                    Method publicDeclaration=publicInterface(cls,name,found.getParameterTypes());
                    if (publicDeclaration!=null) return publicDeclaration;
                    throw new IllegalStateException("API not public: "+found);
                }
                return found;
            });
            return m.invoke(target,args);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(cls.getName()+"."+name,e instanceof InvocationTargetException ? e.getCause():e);
        }
    }
    private static Method publicInterface(Class<?> cls,String name,Class<?>[] args) {
        if (cls==null) return null;
        if (Modifier.isPublic(cls.getModifiers())) try { return cls.getMethod(name,args); } catch(NoSuchMethodException ignored) {}
        for (Class<?> i:cls.getInterfaces()) {Method m=publicInterface(i,name,args); if(m!=null)return m;}
        return publicInterface(cls.getSuperclass(),name,args);
    }
    static Object construct(String clazz,Object...args) {
        try {
            Constructor<?> c=Arrays.stream(type(clazz).getConstructors()).filter(x->fits(x.getParameterTypes(),args))
                .max(Comparator.comparingInt(x->score(x.getParameterTypes(),args))).orElseThrow();
            return c.newInstance(args);
        } catch(ReflectiveOperationException e){throw new IllegalStateException(clazz,e);}
    }
    static double num(Object target,String name,Object...args){return ((Number)call(target,name,args)).doubleValue();}
    static int integer(Object target,String name,Object...args){return ((Number)call(target,name,args)).intValue();}
    static boolean yes(Object target,String name,Object...args){return Boolean.TRUE.equals(call(target,name,args));}
}
