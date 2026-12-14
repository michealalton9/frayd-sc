package com.dev.client.command;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.Locale;
import java.util.regex.Pattern;

final class MathAnswer {
	private static final Pattern LEAD = Pattern.compile("^(what\\s*['’]?\\s*s|what\\s+is|calculate|calc|solve|compute|how\\s+much\\s+is)\\s+");
	private static final Pattern TIMES = Pattern.compile("(?<=[\\d)\\s])[x×](?=[\\s\\d(])");
	private static final Pattern THOUSANDS = Pattern.compile("(?<=\\d),(?=\\d{3})");
	private static final Pattern ALLOWED = Pattern.compile("[0-9+\\-*/^().\\s]+");
	private static final MathContext PRECISION = new MathContext(10);

	private final String text;
	private int pos;
	private boolean binary;

	private MathAnswer(String text) {
		this.text = text;
	}

	static String solve(String query) {
		String expression = query.toLowerCase(Locale.ROOT).strip();
		expression = LEAD.matcher(expression).replaceFirst("");
		expression = TIMES.matcher(expression).replaceAll("*");
		expression = THOUSANDS.matcher(expression).replaceAll("");
		expression = expression.replace("÷", "/").replace("?", "").replace("=", "").replaceAll("\\s+", " ").strip();
		if (expression.isEmpty() || !ALLOWED.matcher(expression).matches()) {
			return null;
		}
		MathAnswer parser = new MathAnswer(expression);
		try {
			double value = parser.expression();
			parser.skip();
			if (parser.pos != expression.length() || !parser.binary || Double.isNaN(value) || Double.isInfinite(value)) {
				return null;
			}
			return expression + " = " + format(value);
		} catch (IllegalStateException e) {
			return null;
		}
	}

	private static String format(double value) {
		if (value == Math.rint(value) && Math.abs(value) < 1.0E15) {
			return Long.toString((long) value);
		}
		BigDecimal rounded = new BigDecimal(value).round(PRECISION).stripTrailingZeros();
		return Math.abs(value) >= 1.0E15 || Math.abs(rounded.scale()) > 12 ? rounded.toString() : rounded.toPlainString();
	}

	private double expression() {
		double value = term();
		while (true) {
			if (eat('+')) {
				value += term();
				this.binary = true;
			} else if (eat('-')) {
				value -= term();
				this.binary = true;
			} else {
				return value;
			}
		}
	}

	private double term() {
		double value = unary();
		while (true) {
			if (eat('*')) {
				value *= unary();
				this.binary = true;
			} else if (eat('/')) {
				value /= unary();
				this.binary = true;
			} else {
				return value;
			}
		}
	}

	private double unary() {
		if (eat('-')) {
			return -unary();
		}
		if (eat('+')) {
			return unary();
		}
		double base = primary();
		if (eat('^')) {
			this.binary = true;
			return Math.pow(base, unary());
		}
		return base;
	}

	private double primary() {
		if (eat('(')) {
			double value = expression();
			if (!eat(')')) {
				throw new IllegalStateException();
			}
			return value;
		}
		skip();
		int start = this.pos;
		while (this.pos < this.text.length() && (Character.isDigit(this.text.charAt(this.pos)) || this.text.charAt(this.pos) == '.')) {
			this.pos++;
		}
		if (start == this.pos) {
			throw new IllegalStateException();
		}
		try {
			return Double.parseDouble(this.text.substring(start, this.pos));
		} catch (NumberFormatException e) {
			throw new IllegalStateException();
		}
	}

	private boolean eat(char c) {
		skip();
		if (this.pos < this.text.length() && this.text.charAt(this.pos) == c) {
			this.pos++;
			return true;
		}
		return false;
	}

	private void skip() {
		while (this.pos < this.text.length() && this.text.charAt(this.pos) == ' ') {
			this.pos++;
		}
	}
}
