package com.dev.client.inject;

import org.objectweb.asm.Type;

import java.lang.reflect.Method;
import java.util.Arrays;

final class Patch {
	final Class<?> owner;
	final String name;
	final String descriptor;
	Point point = Point.HEAD;
	Call call;
	Object constant;
	boolean self;
	Action action;
	Method hook;

	private Patch(Class<?> owner, String name, String descriptor) {
		this.owner = owner;
		this.name = name;
		this.descriptor = descriptor;
	}

	static Patch method(Class<?> owner, String name, Class<?> returnType, Class<?>... params) {
		return new Patch(owner, name, descriptor(returnType, params));
	}

	static Patch method(Class<?> owner, String name) {
		return new Patch(owner, name, null);
	}

	Patch head() {
		this.point = Point.HEAD;
		return this;
	}

	Patch tail() {
		this.point = Point.TAIL;
		return this;
	}

	Patch returns() {
		this.point = Point.RETURN;
		return this;
	}

	Patch afterCall(Class<?> owner, String name, Class<?> returnType, Class<?>... params) {
		this.point = Point.AFTER_CALL;
		this.call = new Call(owner, name, descriptor(returnType, params));
		return this;
	}

	Patch wrap(Class<?> owner, String name, Class<?> returnType, Class<?>... params) {
		this.point = Point.CALL;
		this.call = new Call(owner, name, descriptor(returnType, params));
		this.action = Action.WRAP;
		return this;
	}

	Patch constant(Object value) {
		this.point = Point.CONSTANT;
		this.constant = value;
		return this;
	}

	Patch self() {
		this.self = true;
		return this;
	}

	Patch run(Class<?> hooks, String hook) {
		return hook(Action.RUN, hooks, hook);
	}

	Patch cancel(Class<?> hooks, String hook) {
		return hook(Action.CANCEL, hooks, hook);
	}

	Patch replace(Class<?> hooks, String hook) {
		return hook(Action.REPLACE, hooks, hook);
	}

	Patch modify(Class<?> hooks, String hook) {
		return hook(Action.MODIFY, hooks, hook);
	}

	Patch with(Class<?> hooks, String hook) {
		return hook(Action.WRAP, hooks, hook);
	}

	private Patch hook(Action action, Class<?> hooks, String hook) {
		if (this.action != Action.WRAP) {
			this.action = action;
		}
		this.hook = Arrays.stream(hooks.getDeclaredMethods())
				.filter(method -> method.getName().equals(hook))
				.findFirst()
				.orElseThrow(() -> new IllegalStateException("Frayd: no hook " + hooks.getName() + "." + hook));
		return this;
	}

	String label() {
		return this.owner.getSimpleName() + "." + this.name + " -> " + this.hook.getDeclaringClass().getSimpleName() + "." + this.hook.getName();
	}

	private static String descriptor(Class<?> returnType, Class<?>[] params) {
		Type[] types = new Type[params.length];
		for (int i = 0; i < params.length; i++) {
			types[i] = Type.getType(params[i]);
		}
		return Type.getMethodDescriptor(Type.getType(returnType), types);
	}

	enum Point {
		HEAD,
		RETURN,
		TAIL,
		AFTER_CALL,
		CALL,
		CONSTANT
	}

	enum Action {
		RUN,
		CANCEL,
		REPLACE,
		MODIFY,
		WRAP
	}

	record Call(Class<?> owner, String name, String descriptor) {
	}
}
