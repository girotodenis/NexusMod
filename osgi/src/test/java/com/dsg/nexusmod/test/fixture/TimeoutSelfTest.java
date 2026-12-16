package com.dsg.nexusmod.test.fixture;

import java.time.Duration;

import org.pf4j.Extension;

import com.dsg.nexusmod.osgi.PluginSelfTest;
import com.dsg.nexusmod.osgi.PluginSelfTestContext;
import com.dsg.nexusmod.osgi.PluginSelfTestResult;

@Extension
public class TimeoutSelfTest implements PluginSelfTest {

	@Override
	public String name() {
		return "lento";
	}

	@Override
	public Duration timeout() {
		return Duration.ofMillis(150);
	}

	@Override
	public PluginSelfTestResult run(PluginSelfTestContext context) {
		try {
			Thread.sleep(2000);
		} catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
			return PluginSelfTestResult.failed("interrompido");
		}
		return PluginSelfTestResult.passed("não deveria concluir");
	}
}
