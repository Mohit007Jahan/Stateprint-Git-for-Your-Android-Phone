package dev.stateprint.android.privileged;

interface IStateprintUserService {
    String getRuntimeInfo() = 1;
    String getCapabilities() = 2;
    String inspectSystemSettings(String category, String cursor) = 3;
    String inspectPackages(String cursor, int pageSize) = 4;
    String inspectAppOps(String packageName) = 5;
    String applyAllowedSetting(String operationId, String value, String expectedCurrentValue) = 6;
    String verifyOperation(String operationId, String expectedValue) = 7;
    String cancelOperation(String operationId) = 8;
    void destroy() = 16777114;
}
