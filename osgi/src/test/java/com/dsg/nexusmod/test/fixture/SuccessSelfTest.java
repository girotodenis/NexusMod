package com.dsg.nexusmod.test.fixture;

import java.time.Duration;

import org.pf4j.Extension;
import org.slf4j.LoggerFactory;

import com.dsg.nexusmod.osgi.PluginSelfTest;
import com.dsg.nexusmod.osgi.PluginSelfTestContext;
import com.dsg.nexusmod.osgi.PluginSelfTestResult;

@Extension
public class SuccessSelfTest implements PluginSelfTest {

	@Override
	public String name() {
		return "ok";
	}

	@Override
	public Duration timeout() {
		return Duration.ofSeconds(2);
	}

	@Override
	public PluginSelfTestResult run(PluginSelfTestContext context) {
		LoggerFactory.getLogger(SuccessSelfTest.class)
				.warn("self-test ok para {}-{}", context.pluginId(), context.version());
		return PluginSelfTestResult.passed("verificação concluída");
	}
}
