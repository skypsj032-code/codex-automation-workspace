package com.church.recordmod;

public final class ForegroundServiceStartPolicyTest {
    public static void main(String[] args) {
        if (!ForegroundServiceStartPolicy.isLaunchDenial(new IllegalStateException("background")))
            throw new AssertionError("IllegalStateException must count as FGS launch denial");
        if (!ForegroundServiceStartPolicy.isLaunchDenial(new SecurityException("policy")))
            throw new AssertionError("SecurityException must count as FGS launch denial");
        if (ForegroundServiceStartPolicy.isLaunchDenial(new RuntimeException("other")))
            throw new AssertionError("Unrelated errors must not count as FGS launch denial");
        System.out.println("FOREGROUND_SERVICE_START_POLICY_PASS");
    }
}