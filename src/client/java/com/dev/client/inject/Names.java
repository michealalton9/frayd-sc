package com.dev.client.inject;

import net.fabricmc.loader.api.FabricLoader;
import org.objectweb.asm.Type;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.GZIPInputStream;

public final class Names {
	private static final String TABLE = "/frayd/inject/mappings.tsv.gz";
	private static final boolean NAMED = FabricLoader.getInstance().getMappingResolver().getCurrentRuntimeNamespace().equals("named");
	private static Map<String, String> sections;

	private Names() {
	}

	public static String method(Class<?> owner, String name, String descriptor) {
		for (Class<?> type : hierarchy(owner)) {
			String runtime = lookup(type, "m", name, descriptor);
			if (runtime != null) {
				return runtime;
			}
		}
		return name;
	}

	public static String field(Class<?> owner, String name) {
		for (Class<?> type : hierarchy(owner)) {
			String runtime = lookup(type, "f", name, null);
			if (runtime != null) {
				return runtime;
			}
		}
		return name;
	}

	public static MethodHandle method(Class<?> owner, String name, Class<?> returnType, Class<?>... params) {
		String runtime = method(owner, name, Type.getMethodDescriptor(Type.getType(returnType), types(params)));
		for (Class<?> type : hierarchy(owner)) {
			try {
				Method method = type.getDeclaredMethod(runtime, params);
				method.setAccessible(true);
				return MethodHandles.lookup().unreflect(method);
			} catch (NoSuchMethodException ignored) {
			} catch (IllegalAccessException e) {
				throw new IllegalStateException(e);
			}
		}
		throw new IllegalStateException("Frayd: no method " + owner.getName() + "." + name + " (" + runtime + ")");
	}

	public static MethodHandle getter(Class<?> owner, String name) {
		try {
			return MethodHandles.lookup().unreflectGetter(declaredField(owner, name));
		} catch (IllegalAccessException e) {
			throw new IllegalStateException(e);
		}
	}

	public static MethodHandle setter(Class<?> owner, String name) {
		try {
			return MethodHandles.lookup().unreflectSetter(declaredField(owner, name));
		} catch (IllegalAccessException e) {
			throw new IllegalStateException(e);
		}
	}

	private static Field declaredField(Class<?> owner, String name) {
		String runtime = field(owner, name);
		for (Class<?> type : hierarchy(owner)) {
			try {
				Field field = type.getDeclaredField(runtime);
				field.setAccessible(true);
				return field;
			} catch (NoSuchFieldException ignored) {
			}
		}
		throw new IllegalStateException("Frayd: no field " + owner.getName() + "." + name + " (" + runtime + ")");
	}

	private static Type[] types(Class<?>[] classes) {
		Type[] types = new Type[classes.length];
		for (int i = 0; i < classes.length; i++) {
			types[i] = Type.getType(classes[i]);
		}
		return types;
	}

	private static Set<Class<?>> hierarchy(Class<?> owner) {
		Set<Class<?>> types = new LinkedHashSet<>();
		Deque<Class<?>> queue = new ArrayDeque<>();
		queue.add(owner);
		while (!queue.isEmpty()) {
			Class<?> type = queue.poll();
			if (types.add(type)) {
				if (type.getSuperclass() != null) {
					queue.add(type.getSuperclass());
				}
				queue.addAll(List.of(type.getInterfaces()));
			}
		}
		return types;
	}

	private static String lookup(Class<?> owner, String kind, String name, String descriptor) {
		if (NAMED) {
			return null;
		}
		String section = sections().get(owner.getName().replace('.', '/'));
		if (section == null) {
			return null;
		}
		for (String line : section.split("\n")) {
			String[] parts = line.split("\t");
			if (parts.length == 4 && parts[0].equals(kind) && parts[3].equals(name) && (descriptor == null || parts[1].equals(descriptor))) {
				return parts[2];
			}
		}
		return null;
	}

	private static synchronized Map<String, String> sections() {
		if (sections != null) {
			return sections;
		}
		Map<String, String> loaded = new HashMap<>();
		try (InputStream stream = Names.class.getResourceAsStream(TABLE)) {
			if (stream == null) {
				throw new IllegalStateException("Frayd: missing " + TABLE);
			}
			BufferedReader reader = new BufferedReader(new InputStreamReader(new GZIPInputStream(stream), StandardCharsets.UTF_8));
			String owner = null;
			StringBuilder section = new StringBuilder();
			for (String line = reader.readLine(); line != null; line = reader.readLine()) {
				if (line.startsWith("c\t")) {
					if (owner != null && !section.isEmpty()) {
						loaded.put(owner, section.toString());
					}
					owner = line.substring(2);
					section.setLength(0);
				} else {
					section.append(line).append('\n');
				}
			}
			if (owner != null && !section.isEmpty()) {
				loaded.put(owner, section.toString());
			}
		} catch (IOException e) {
			throw new IllegalStateException("Frayd: couldn't read " + TABLE, e);
		}
		sections = loaded;
		return loaded;
	}
}
