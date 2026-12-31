package dev.delesk1jx.skyrule.core;

/** A spherical area around a point, used by the {@code region} player condition. */
public record Region(double x, double y, double z, double radius) {
    public boolean contains(double px, double py, double pz) {
        double dx = px - this.x;
        double dy = py - this.y;
        double dz = pz - this.z;
        return dx * dx + dy * dy + dz * dz <= this.radius * this.radius;
    }
}
