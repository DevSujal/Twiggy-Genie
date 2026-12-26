package com.twiggy.genie.config;

import java.math.BigDecimal;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.commerce")
public class AppCommerceProperties {

	private long confirmationTtlSeconds = 300L;
	private long orderSimulatorStepSeconds = 20L;
	private BigDecimal reconfirmationThreshold = BigDecimal.valueOf(2000);
	private boolean simulatorEnabled = true;

	public long getConfirmationTtlSeconds() {
		return confirmationTtlSeconds;
	}

	public void setConfirmationTtlSeconds(long confirmationTtlSeconds) {
		this.confirmationTtlSeconds = confirmationTtlSeconds;
	}

	public long getOrderSimulatorStepSeconds() {
		return orderSimulatorStepSeconds;
	}

	public void setOrderSimulatorStepSeconds(long orderSimulatorStepSeconds) {
		this.orderSimulatorStepSeconds = orderSimulatorStepSeconds;
	}

	public BigDecimal getReconfirmationThreshold() {
		return reconfirmationThreshold;
	}

	public void setReconfirmationThreshold(BigDecimal reconfirmationThreshold) {
		this.reconfirmationThreshold = reconfirmationThreshold;
	}

	public boolean isSimulatorEnabled() {
		return simulatorEnabled;
	}

	public void setSimulatorEnabled(boolean simulatorEnabled) {
		this.simulatorEnabled = simulatorEnabled;
	}
}
