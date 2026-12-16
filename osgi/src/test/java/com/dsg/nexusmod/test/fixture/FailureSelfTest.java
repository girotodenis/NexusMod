package com.dsg.nexusmod.test.fixture;

import java.time.Duration;

import org.pf4j.Extension;

import com.dsg.nexusmod.osgi.PluginSelfTest;
import com.dsg.nexusmod.osgi.PluginSelfTestContext;
import com.dsg.nexusmod.osgi.PluginSelfTestResult;

@Extension
public class FailureSelfTest implements PluginSelfTest {

	@Override
	public String name() {
		return "falha";
	}

	@Override
	public Duration timeout() {
		return Duration.ofSeconds(2);
	}

	@Override
	public PluginSelfTestResult run(PluginSelfTestContext context) {
		return PluginSelfTestResult.failed("condição esperada falhou");
	}
}
