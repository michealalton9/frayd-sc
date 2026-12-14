package com.dev.client.inject;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

import java.lang.instrument.ClassFileTransformer;
import java.security.ProtectionDomain;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class Patcher implements ClassFileTransformer, Opcodes {
	private final Map<String, List<Patch>> byClass = new HashMap<>();
	private final Map<Patch, Integer> applied = new LinkedHashMap<>();
	private final Map<String, Throwable> failures = new LinkedHashMap<>();

	Patcher(List<Patch> patches) {
		for (Patch patch : patches) {
			this.byClass.computeIfAbsent(Type.getInternalName(patch.owner), name -> new ArrayList<>()).add(patch);
			this.applied.put(patch, 0);
		}
	}

	List<Class<?>> targets() {
		List<Class<?>> targets = new ArrayList<>();
		for (List<Patch> patches : this.byClass.values()) {
			targets.add(patches.getFirst().owner);
		}
		return targets;
	}

	synchronized List<String> missing() {
		List<String> missing = new ArrayList<>();
		this.applied.forEach((patch, count) -> {
			if (count == 0) {
				missing.add(patch.label());
			}
		});
		return missing;
	}

	synchronized Map<String, Throwable> takeFailures() {
		Map<String, Throwable> taken = new LinkedHashMap<>(this.failures);
		this.failures.clear();
		return taken;
	}

	@Override
	public byte[] transform(ClassLoader loader, String className, Class<?> redefined, ProtectionDomain domain, byte[] bytes) {
		List<Patch> patches = this.byClass.get(className);
		if (patches == null) {
			return null;
		}
		try {
			ClassNode node = new ClassNode();
			new ClassReader(bytes).accept(node, 0);
			synchronized (this) {
				for (Patch patch : patches) {
					this.applied.put(patch, apply(node, patch));
				}
			}
			ClassWriter writer = new HierarchyWriter(loader);
			node.accept(writer);
			return writer.toByteArray();
		} catch (Throwable e) {
			synchronized (this) {
				this.failures.put(className, e);
			}
			return null;
		}
	}

	private static int apply(ClassNode node, Patch patch) {
		String name = Names.method(patch.owner, patch.name, patch.descriptor);
		MethodNode method = null;
		for (MethodNode candidate : node.methods) {
			if (candidate.name.equals(name) && (patch.descriptor == null || candidate.desc.equals(patch.descriptor))) {
				method = candidate;
				break;
			}
		}
		if (method == null) {
			return 0;
		}
		List<AbstractInsnNode> spots = spots(method, patch);
		for (AbstractInsnNode spot : spots) {
			switch (patch.point) {
				case HEAD -> method.instructions.insert(body(method, patch));
				case RETURN, TAIL -> method.instructions.insertBefore(spot, body(method, patch));
				case AFTER_CALL, CONSTANT -> method.instructions.insert(spot, body(method, patch));
				case CALL -> {
					method.instructions.insertBefore(spot, hookCall(patch));
					Type result = Type.getReturnType(((MethodInsnNode) spot).desc);
					if (result.getSort() == Type.OBJECT && !result.getInternalName().equals("java/lang/Object")
							&& patch.hook.getReturnType() == Object.class) {
						method.instructions.insertBefore(spot, new TypeInsnNode(CHECKCAST, result.getInternalName()));
					}
					method.instructions.remove(spot);
				}
			}
		}
		return spots.size();
	}

	private static List<AbstractInsnNode> spots(MethodNode method, Patch patch) {
		List<AbstractInsnNode> spots = new ArrayList<>();
		if (patch.point == Patch.Point.HEAD) {
			spots.add(method.instructions.getFirst());
			return spots;
		}
		String callOwner = patch.call == null ? null : Type.getInternalName(patch.call.owner());
		String callName = patch.call == null ? null : Names.method(patch.call.owner(), patch.call.name(), patch.call.descriptor());
		for (AbstractInsnNode insn : method.instructions) {
			boolean returns = insn.getOpcode() >= IRETURN && insn.getOpcode() <= RETURN;
			boolean call = insn instanceof MethodInsnNode invoke && callOwner != null
					&& invoke.owner.equals(callOwner) && invoke.name.equals(callName) && invoke.desc.equals(patch.call.descriptor());
			boolean matches = switch (patch.point) {
				case RETURN, TAIL -> returns;
				case CONSTANT -> pushes(insn, patch.constant);
				default -> call;
			};
			if (matches) {
				spots.add(insn);
			}
		}
		if (patch.point == Patch.Point.TAIL && spots.size() > 1) {
			return List.of(spots.getLast());
		}
		return spots;
	}

	private static boolean pushes(AbstractInsnNode insn, Object value) {
		Object pushed = switch (insn.getOpcode()) {
			case BIPUSH, SIPUSH -> ((IntInsnNode) insn).operand;
			case ICONST_M1, ICONST_0, ICONST_1, ICONST_2, ICONST_3, ICONST_4, ICONST_5 -> insn.getOpcode() - ICONST_0;
			case LCONST_0, LCONST_1 -> (long) (insn.getOpcode() - LCONST_0);
			case LDC -> ((LdcInsnNode) insn).cst;
			default -> null;
		};
		return value.equals(pushed);
	}

	private static InsnList body(MethodNode method, Patch patch) {
		Type returnType = Type.getReturnType(method.desc);
		InsnList list = new InsnList();
		list.add(arguments(method, patch));
		list.add(hookCall(patch));
		switch (patch.action) {
			case RUN -> {
				Class<?> result = patch.hook.getReturnType();
				if (result != void.class) {
					list.add(new InsnNode(result == long.class || result == double.class ? POP2 : POP));
				}
			}
			case CANCEL -> {
				LabelNode keepGoing = new LabelNode();
				list.add(new JumpInsnNode(IFEQ, keepGoing));
				list.add(defaultValue(returnType));
				list.add(new InsnNode(returnType.getOpcode(IRETURN)));
				list.add(keepGoing);
			}
			case REPLACE -> {
				LabelNode keepGoing = new LabelNode();
				list.add(new InsnNode(DUP));
				list.add(new JumpInsnNode(IFNULL, keepGoing));
				list.add(unbox(returnType));
				list.add(new InsnNode(returnType.getOpcode(IRETURN)));
				list.add(keepGoing);
				list.add(new InsnNode(POP));
			}
			case MODIFY -> {
				if (returnType.getSort() == Type.OBJECT && patch.hook.getReturnType() == Object.class) {
					list.add(new TypeInsnNode(CHECKCAST, returnType.getInternalName()));
				}
			}
			case WRAP -> {
			}
		}
		return list;
	}

	private static InsnList arguments(MethodNode method, Patch patch) {
		InsnList list = new InsnList();
		boolean isStatic = (method.access & ACC_STATIC) != 0;
		Type[] params = Type.getArgumentTypes(method.desc);
		int count = patch.hook.getParameterCount() - (patch.self ? 1 : 0) - (patch.action == Patch.Action.MODIFY ? 1 : 0);
		if (patch.self) {
			list.add(new VarInsnNode(ALOAD, 0));
		}
		int index = isStatic ? 0 : 1;
		for (int i = 0; i < count && i < params.length; i++) {
			list.add(new VarInsnNode(params[i].getOpcode(ILOAD), index));
			index += params[i].getSize();
		}
		return list;
	}

	private static MethodInsnNode hookCall(Patch patch) {
		return new MethodInsnNode(INVOKESTATIC, Type.getInternalName(patch.hook.getDeclaringClass()), patch.hook.getName(),
				Type.getMethodDescriptor(patch.hook), false);
	}

	private static AbstractInsnNode defaultValue(Type type) {
		return switch (type.getSort()) {
			case Type.VOID -> new InsnNode(NOP);
			case Type.LONG -> new InsnNode(LCONST_0);
			case Type.FLOAT -> new InsnNode(FCONST_0);
			case Type.DOUBLE -> new InsnNode(DCONST_0);
			case Type.OBJECT, Type.ARRAY -> new InsnNode(ACONST_NULL);
			default -> new InsnNode(ICONST_0);
		};
	}

	private static InsnList unbox(Type type) {
		InsnList list = new InsnList();
		String box = switch (type.getSort()) {
			case Type.BOOLEAN -> "java/lang/Boolean";
			case Type.CHAR -> "java/lang/Character";
			case Type.BYTE -> "java/lang/Byte";
			case Type.SHORT -> "java/lang/Short";
			case Type.INT -> "java/lang/Integer";
			case Type.LONG -> "java/lang/Long";
			case Type.FLOAT -> "java/lang/Float";
			case Type.DOUBLE -> "java/lang/Double";
			default -> null;
		};
		if (box == null) {
			list.add(new TypeInsnNode(CHECKCAST, type.getInternalName()));
		} else {
			list.add(new TypeInsnNode(CHECKCAST, box));
			list.add(new MethodInsnNode(INVOKEVIRTUAL, box, type.getClassName() + "Value", "()" + type.getDescriptor(), false));
		}
		return list;
	}

	private static final class HierarchyWriter extends ClassWriter {
		private final ClassLoader loader;

		HierarchyWriter(ClassLoader loader) {
			super(COMPUTE_FRAMES);
			this.loader = loader;
		}

		@Override
		protected String getCommonSuperClass(String first, String second) {
			Class<?> a = find(first);
			Class<?> b = find(second);
			if (a == null || b == null) {
				return "java/lang/Object";
			}
			if (a.isAssignableFrom(b)) {
				return first;
			}
			if (b.isAssignableFrom(a)) {
				return second;
			}
			if (a.isInterface() || b.isInterface()) {
				return "java/lang/Object";
			}
			do {
				a = a.getSuperclass();
			} while (!a.isAssignableFrom(b));
			return Type.getInternalName(a);
		}

		@Override
		protected ClassLoader getClassLoader() {
			return this.loader;
		}

		private Class<?> find(String name) {
			try {
				return Class.forName(name.replace('/', '.'), false, this.loader);
			} catch (Throwable e) {
				return null;
			}
		}
	}
}
