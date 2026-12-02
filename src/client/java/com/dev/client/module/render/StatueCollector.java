package com.dev.client.module.render;

import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.function.Function;

final class StatueCollector {
	private StatueCollector() {
	}

	static SubmitNodeCollector wrap(SubmitNodeCollector delegate, Function<RenderType, RenderType> types) {
		return (SubmitNodeCollector) proxy(SubmitNodeCollector.class, delegate, types);
	}

	private static Object proxy(Class<?> type, Object delegate, Function<RenderType, RenderType> types) {
		InvocationHandler handler = (proxy, method, args) -> handle(proxy, delegate, types, method, args);
		return Proxy.newProxyInstance(StatueCollector.class.getClassLoader(), new Class<?>[]{type}, handler);
	}

	private static Object handle(Object proxy, Object delegate, Function<RenderType, RenderType> types, Method method, Object[] args) throws Throwable {
		if (method.getDeclaringClass() == Object.class) {
			return switch (method.getName()) {
				case "equals" -> proxy == args[0];
				case "hashCode" -> System.identityHashCode(proxy);
				default -> "StatueCollector";
			};
		}
		if (OrderedSubmitNodeCollector.class.isAssignableFrom(method.getReturnType())) {
			return proxy(OrderedSubmitNodeCollector.class, invoke(method, delegate, args), types);
		}
		if (args == null) {
			return null;
		}
		boolean drawn = false;
		for (int i = 0; i < args.length; i++) {
			if (args[i] instanceof RenderType original) {
				RenderType replaced = types.apply(original);
				if (replaced == null) {
					return null;
				}
				args[i] = replaced;
				drawn = true;
			} else if (args[i] instanceof ItemStackRenderState.FoilType) {
				args[i] = ItemStackRenderState.FoilType.NONE;
			}
		}
		return drawn ? invoke(method, delegate, args) : null;
	}

	private static Object invoke(Method method, Object delegate, Object[] args) throws Throwable {
		try {
			return method.invoke(delegate, args);
		} catch (InvocationTargetException e) {
			throw e.getCause();
		}
	}
}
