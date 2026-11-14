package com.dev.inject;

record Game(long pid, String player, String instance, String version, boolean injected) {
	Game withInjected(boolean injected) {
		return new Game(this.pid, this.player, this.instance, this.version, injected);
	}
}
