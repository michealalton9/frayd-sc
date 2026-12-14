package com.dev.client.module.render;

import com.dev.Frayd;
import com.dev.client.hook.Access;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.CompiledRenderPipeline;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.shaders.ShaderType;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.ShaderManager;
import net.minecraft.resources.Identifier;
import org.joml.Vector3fc;
import org.lwjgl.system.MemoryStack;

import java.time.LocalDateTime;
import java.util.Locale;
import java.util.OptionalInt;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class SkyShader {
	private static final String UNIFORM_BLOCK = "FraydSky";
	private static final int UNIFORM_SIZE = 6 * 16;
	private static final Pattern VERSION_LINE = Pattern.compile("(?m)^\\s*#\\s*(?:version|extension).*$");
	private static final Pattern MAIN_IMAGE = Pattern.compile("\\bmainImage\\s*\\(");
	private static final Pattern MAIN_FUNCTION = Pattern.compile("\\bvoid\\s+main\\s*\\(\\s*(?:void\\s*)?\\)");
	private static final Pattern CHANNEL = Pattern.compile("\\biChannel\\d");
	private static final String PRECISION = "(?:(?:lowp|mediump|highp)\\s+)?";
	private static final Pattern UNIFORM = Pattern.compile("(?m)^[ \\t]*uniform\\s+" + PRECISION + "(\\w+)\\s+([\\w\\s,]+?)\\s*;");
	private static final Pattern VARYING = Pattern.compile("(?m)^[ \\t]*(?:varying|in)\\s+" + PRECISION + "(\\w+)\\s+(\\w+)\\s*;");
	private static final Pattern OUTPUT = Pattern.compile("(?m)^[ \\t]*(?:layout\\s*\\([^)]*\\)\\s*)?out\\s+" + PRECISION + "vec4\\s+(\\w+)\\s*;");
	private static final Pattern FRAG_COORD = Pattern.compile("\\bgl_FragCoord\\b");
	private static final Pattern FRAG_COLOR = Pattern.compile("\\bgl_FragColor\\b");
	private static final Set<String> PROVIDED = Set.of("iTime", "iTimeDelta", "iFrame", "iFrameRate", "iDate", "iMouse", "iResolution");
	private static final Pattern PROVIDED_DEFINE = Pattern.compile("(?m)^[ \\t]*#[ \\t]*define[ \\t]+(?:" + String.join("|", PROVIDED) + ")\\b.*$");
	private static final Set<String> TIME_NAMES = Set.of("time", "u_time", "utime", "globaltime", "itime");
	private static final Set<String> RESOLUTION_NAMES = Set.of("resolution", "u_resolution", "uresolution", "iresolution", "screensize", "u_screensize");
	private static final Set<String> MOUSE_NAMES = Set.of("mouse", "u_mouse", "umouse", "imouse");
	private static final Set<String> ALPHA_NAMES = Set.of("alpha", "opacity", "u_alpha");
	private static final String HEADER = """
			#version 330

			layout(std140) uniform FraydSky {
			    vec4 frayd_Forward;
			    vec4 frayd_Right;
			    vec4 frayd_Up;
			    vec4 frayd_Screen;
			    vec4 frayd_Time;
			    vec4 frayd_Date;
			};

			out vec4 frayd_FragColor;

			#define iTime frayd_Time.x
			#define iTimeDelta frayd_Time.y
			#define iFrame int(frayd_Time.z)
			#define iFrameRate frayd_Time.w
			#define iDate frayd_Date
			const vec4 iMouse = vec4(0.0);
			const vec3 iResolution = RESOLUTION;
			vec3 iDirection;

			""";
	private static final String SANDBOX_HEADER = """
			vec4 frayd_FragCoord;
			vec4 frayd_OutColor = vec4(0.0);

			""";
	private static final String DOME_RESOLUTION = "vec3(1024.0, 1024.0, 1.0)";
	private static final String PANORAMA_RESOLUTION = "vec3(2048.0, 1024.0, 1.0)";
	private static final String DIRECTION = """

			vec2 frayd_panorama() {
			    vec2 frayd_ndc = gl_FragCoord.xy / frayd_Screen.xy * 2.0 - 1.0;
			    iDirection = normalize(frayd_Forward.xyz + frayd_ndc.x * frayd_Right.xyz + frayd_ndc.y * frayd_Up.xyz);
			    PROJECTION
			}
			""";
	private static final String DOME = """
			vec2 frayd_p = vec2(iDirection.x, -iDirection.z) / (1.0 + abs(iDirection.y));
			    return (frayd_p * 0.5 + 0.5) * iResolution.xy;""";
	private static final String PANORAMA = """
			float frayd_u = abs(atan(iDirection.x, -iDirection.z)) / 3.14159265359;
			    float frayd_v = asin(clamp(iDirection.y, -1.0, 1.0)) / 3.14159265359 + 0.5;
			    return vec2(frayd_u, frayd_v) * iResolution.xy;""";
	private static final String SHADERTOY_MAIN = DIRECTION + """

			void main() {
			    vec4 frayd_color = vec4(0.0, 0.0, 0.0, 1.0);
			    mainImage(frayd_color, frayd_panorama());
			    frayd_FragColor = vec4(frayd_color.rgb, 1.0);
			}
			""";
	private static final String SANDBOX_MAIN = DIRECTION + """

			void main() {
			    frayd_FragCoord = vec4(frayd_panorama(), 0.5, 1.0);
			    frayd_userMain();
			    frayd_FragColor = vec4(OUTPUT.rgb, 1.0);
			}
			""";

	private static int counter;
	private static RenderPipeline pipeline;
	private static Identifier fragmentId;
	private static String fragment;
	private static boolean valid;
	private static GpuBuffer uniforms;
	private static long startNanos;
	private static long lastNanos;
	private static int frame;

	private SkyShader() {
	}

	static String load(String code, boolean dome) {
		String projection = dome ? DOME : PANORAMA;
		unload();
		code = VERSION_LINE.matcher(code).replaceAll("");
		code = PROVIDED_DEFINE.matcher(code).replaceAll("");
		if (CHANNEL.matcher(code).find()) {
			return "it reads iChannel textures, which aren't supported.";
		}
		String body;
		if (MAIN_FUNCTION.matcher(code).find()) {
			body = sandbox(code, projection);
			if (body == null) {
				return "it reads textures (sampler uniforms), which aren't supported.";
			}
		} else if (MAIN_IMAGE.matcher(code).find()) {
			body = code + SHADERTOY_MAIN.replace("PROJECTION", projection);
		} else {
			return "it has no mainImage or main function.";
		}
		counter++;
		fragmentId = Frayd.id("sky_shade/user_" + counter);
		fragment = HEADER.replace("RESOLUTION", dome ? DOME_RESOLUTION : PANORAMA_RESOLUTION) + body;
		pipeline = RenderPipeline.builder(RenderPipelines.POST_PROCESSING_SNIPPET)
				.withLocation(Frayd.id("pipeline/sky_shade_" + counter))
				.withVertexShader("core/screenquad")
				.withFragmentShader(fragmentId)
				.withUniform(UNIFORM_BLOCK, UniformType.UNIFORM_BUFFER)
				.build();
		valid = compile().isValid();
		startNanos = System.nanoTime();
		lastNanos = startNanos;
		frame = 0;
		if (!valid) {
			pipeline = null;
			return "it didn't compile. The game log has the shader compiler's error.";
		}
		return null;
	}

	private static String sandbox(String code, String projection) {
		Matcher uniforms = UNIFORM.matcher(code);
		StringBuilder out = new StringBuilder();
		while (uniforms.find()) {
			String type = uniforms.group(1);
			if (type.startsWith("sampler") || type.startsWith("image")) {
				return null;
			}
			StringBuilder defines = new StringBuilder("\n");
			for (String name : uniforms.group(2).split(",")) {
				name = name.trim();
				if (!name.isEmpty() && !PROVIDED.contains(name)) {
					defines.append("#define ").append(name).append(' ').append(uniformValue(type, name)).append('\n');
				}
			}
			uniforms.appendReplacement(out, Matcher.quoteReplacement(defines.toString()));
		}
		uniforms.appendTail(out);
		code = out.toString();
		Matcher varyings = VARYING.matcher(code);
		out = new StringBuilder();
		while (varyings.find()) {
			String type = varyings.group(1);
			String name = varyings.group(2);
			String value = name.equals("surfacePosition") && type.equals("vec2")
					? "((frayd_FragCoord.xy / iResolution.xy * 2.0 - 1.0) * vec2(iResolution.x / iResolution.y, 1.0))"
					: type + "(0.0)";
			varyings.appendReplacement(out, Matcher.quoteReplacement("\n#define " + name + " " + value + "\n"));
		}
		varyings.appendTail(out);
		code = out.toString();
		String output = "frayd_OutColor";
		Matcher outputs = OUTPUT.matcher(code);
		if (outputs.find()) {
			output = outputs.group(1);
			code = outputs.replaceFirst(Matcher.quoteReplacement("vec4 " + output + " = vec4(0.0);"));
		}
		code = FRAG_COLOR.matcher(code).replaceAll("frayd_OutColor");
		code = FRAG_COORD.matcher(code).replaceAll("frayd_FragCoord");
		code = MAIN_FUNCTION.matcher(code).replaceFirst("void frayd_userMain()");
		return SANDBOX_HEADER + code + SANDBOX_MAIN.replace("OUTPUT", output).replace("PROJECTION", projection);
	}

	private static String uniformValue(String type, String name) {
		String key = name.toLowerCase(Locale.ROOT);
		if (TIME_NAMES.contains(key)) {
			return type.equals("float") ? "iTime" : type + "(iTime)";
		}
		if (RESOLUTION_NAMES.contains(key)) {
			return switch (type) {
				case "vec2" -> "iResolution.xy";
				case "vec3" -> "iResolution";
				case "vec4" -> "vec4(iResolution, 1.0)";
				default -> type + "(iResolution.x)";
			};
		}
		if (MOUSE_NAMES.contains(key)) {
			return type + "(0.5)";
		}
		if (ALPHA_NAMES.contains(key)) {
			return type + "(1.0)";
		}
		return type + "(0.0)";
	}

	static void unload() {
		pipeline = null;
		fragment = null;
		valid = false;
	}

	static boolean ready() {
		return pipeline != null && valid;
	}

	static boolean draw() {
		if (!ready()) {
			return false;
		}
		valid = compile().isValid();
		if (!valid) {
			return false;
		}
		Minecraft mc = Minecraft.getInstance();
		RenderTarget target = mc.getMainRenderTarget();
		Camera camera = mc.gameRenderer.getMainCamera();
		float partialTick = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		float fov = Access.getFov(mc.gameRenderer, camera, partialTick, true);
		float tanHalf = (float) Math.tan(Math.toRadians(fov) / 2.0);
		float aspect = target.width / (float) Math.max(1, target.height);
		Vector3fc forward = camera.forwardVector();
		Vector3fc up = camera.upVector();
		Vector3fc left = camera.leftVector();
		long now = System.nanoTime();
		float time = (now - startNanos) / 1.0E9F;
		float delta = (now - lastNanos) / 1.0E9F;
		lastNanos = now;
		LocalDateTime date = LocalDateTime.now();
		if (uniforms == null) {
			uniforms = RenderSystem.getDevice().createBuffer(() -> "Frayd sky shade", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, UNIFORM_SIZE);
		}
		try (MemoryStack stack = MemoryStack.stackPush()) {
			RenderSystem.getDevice().createCommandEncoder().writeToBuffer(uniforms.slice(), Std140Builder.onStack(stack, UNIFORM_SIZE)
					.putVec4(forward.x(), forward.y(), forward.z(), 0.0F)
					.putVec4(-left.x() * tanHalf * aspect, -left.y() * tanHalf * aspect, -left.z() * tanHalf * aspect, 0.0F)
					.putVec4(up.x() * tanHalf, up.y() * tanHalf, up.z() * tanHalf, 0.0F)
					.putVec4(target.width, target.height, 0.0F, 0.0F)
					.putVec4(time, delta, frame++, delta > 0.0F ? 1.0F / delta : 0.0F)
					.putVec4(date.getYear(), date.getMonthValue() - 1, date.getDayOfMonth(), date.toLocalTime().toSecondOfDay() + date.getNano() / 1.0E9F)
					.get());
		}
		try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder()
				.createRenderPass(() -> "Frayd sky shade", target.getColorTextureView(), OptionalInt.empty())) {
			pass.setPipeline(pipeline);
			RenderSystem.bindDefaultUniforms(pass);
			pass.setUniform(UNIFORM_BLOCK, uniforms);
			pass.draw(0, 3);
		}
		return true;
	}

	private static CompiledRenderPipeline compile() {
		ShaderManager shaders = Minecraft.getInstance().getShaderManager();
		Identifier id = fragmentId;
		String source = fragment;
		return RenderSystem.getDevice().precompilePipeline(pipeline,
				(location, type) -> type == ShaderType.FRAGMENT && location.equals(id) ? source : shaders.getShader(location, type));
	}
}
