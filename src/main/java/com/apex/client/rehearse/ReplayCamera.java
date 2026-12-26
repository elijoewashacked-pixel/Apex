package com.apex.client.rehearse;

import java.util.Map;

/** Independent replay-view camera; all movement is editor-local and never touches the player. */
public final class ReplayCamera {
    private double x;
    private double y;
    private double z;
    private float yaw;
    private float pitch;
    private float roll;
    private float fov = 72.0f;
    private float moveSpeed = 8.0f;
    private float sensitivity = 0.18f;
    private double focusDistance = 6.0;
    private boolean thirdPerson;
    private boolean initialized;

    public void reset(ReplayDocument.CameraState state) {
        if (state == null) return;
        x = state.x();
        y = state.y();
        z = state.z();
        yaw = state.yaw();
        pitch = clampPitch(state.pitch());
        roll = 0.0f;
        fov = 72.0f;
        focusDistance = 6.0;
        thirdPerson = false;
        initialized = true;
    }

    public void setPose(double x, double y, double z,
                         float yaw, float pitch, float roll, float fov) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.yaw = wrap(yaw);
        this.pitch = clampPitch(pitch);
        this.roll = wrap(roll);
        this.fov = Math.max(35.0f, Math.min(110.0f, fov));
        this.thirdPerson = false;
        this.initialized = true;
    }

    public boolean isInitialized() { return initialized; }
    public double x() { return x; }
    public double y() { return y; }
    public double z() { return z; }
    public float yaw() { return yaw; }
    public float pitch() { return pitch; }
    public float roll() { return roll; }
    public float fov() { return fov; }
    public float moveSpeed() { return moveSpeed; }
    public float sensitivity() { return sensitivity; }
    public double focusDistance() { return focusDistance; }
    public boolean thirdPerson() { return thirdPerson; }

    public double viewX(ReplayDocument.ReplayFrame frame) {
        return thirdPerson && frame != null
                ? frame.player().x() + 0.0 - forwardX() * focusDistance : x;
    }

    public double viewY(ReplayDocument.ReplayFrame frame) {
        return thirdPerson && frame != null
                ? frame.player().y() + 1.45 - forwardY() * focusDistance : y;
    }

    public double viewZ(ReplayDocument.ReplayFrame frame) {
        return thirdPerson && frame != null
                ? frame.player().z() + 0.0 - forwardZ() * focusDistance : z;
    }

    private double forwardX() {
        return -Math.sin(Math.toRadians(yaw)) * Math.cos(Math.toRadians(pitch));
    }

    private double forwardY() {
        return -Math.sin(Math.toRadians(pitch));
    }

    private double forwardZ() {
        return Math.cos(Math.toRadians(yaw)) * Math.cos(Math.toRadians(pitch));
    }

    public void look(double deltaX, double deltaY) {
        yaw = wrap(yaw + (float) (deltaX * sensitivity));
        pitch = clampPitch(pitch + (float) (deltaY * sensitivity));
    }

    public void roll(float amount) {
        roll = wrap(roll + amount);
    }

    public void adjustFov(float amount) {
        fov = Math.max(35.0f, Math.min(110.0f, fov + amount));
    }

    public void adjustSpeed(float amount) {
        moveSpeed = Math.max(1.0f, Math.min(48.0f, moveSpeed + amount));
    }

    public void adjustSensitivity(float amount) {
        sensitivity = Math.max(0.04f, Math.min(0.8f, sensitivity + amount));
    }

    public void adjustFocus(float amount) {
        focusDistance = Math.max(0.5, Math.min(48.0, focusDistance + amount));
    }

    public void toggleThirdPerson() {
        thirdPerson = !thirdPerson;
    }

    public void moveLocal(float forward, float strafe, float vertical,
                          float deltaSeconds, Map<Long, Integer> blocks) {
        float amount = moveSpeed * Math.max(0.0f, Math.min(0.1f, deltaSeconds));
        if (thirdPerson) {
            focusDistance = Math.max(1.0, Math.min(24.0,
                    focusDistance - forward * amount));
            yaw = wrap(yaw + strafe * amount * 9.0f);
            pitch = clampPitch(pitch - vertical * amount * 6.0f);
            return;
        }
        double yawRadians = Math.toRadians(yaw);
        double pitchRadians = Math.toRadians(pitch);
        double cosPitch = Math.cos(pitchRadians);
        double forwardX = -Math.sin(yawRadians) * cosPitch;
        double forwardY = -Math.sin(pitchRadians);
        double forwardZ = Math.cos(yawRadians) * cosPitch;
        double rightX = Math.cos(yawRadians);
        double rightZ = Math.sin(yawRadians);

        double dx = (forwardX * forward + rightX * strafe) * amount;
        double dy = (forwardY * forward + vertical) * amount;
        double dz = (forwardZ * forward + rightZ * strafe) * amount;

        moveAxis(dx, 0.0, 0.0, blocks);
        moveAxis(0.0, dy, 0.0, blocks);
        moveAxis(0.0, 0.0, dz, blocks);
    }

    public void dolly(float amount, Map<Long, Integer> blocks) {
        moveLocal(amount, 0.0f, 0.0f, 0.05f, blocks);
    }

    private void moveAxis(double dx, double dy, double dz, Map<Long, Integer> blocks) {
        double nextX = x + dx;
        double nextY = y + dy;
        double nextZ = z + dz;
        if (!collides(nextX, nextY, nextZ, blocks)) {
            x = nextX;
            y = nextY;
            z = nextZ;
        }
    }

    private static boolean collides(double x, double y, double z, Map<Long, Integer> blocks) {
        if (blocks == null || blocks.isEmpty()) return false;
        int bx = floor(x);
        int by = floor(y);
        int bz = floor(z);
        return blocks.containsKey(ReplayDocument.packBlockPos(bx, by, bz));
    }

    private static int floor(double value) {
        int integer = (int) value;
        return value < integer ? integer - 1 : integer;
    }

    private static float clampPitch(float value) {
        return Math.max(-89.0f, Math.min(89.0f, value));
    }

    private static float wrap(float angle) {
        float value = angle % 360.0f;
        if (value >= 180.0f) value -= 360.0f;
        if (value < -180.0f) value += 360.0f;
        return value;
    }
}
