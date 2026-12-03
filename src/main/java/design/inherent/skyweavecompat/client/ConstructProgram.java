package design.inherent.skyweavecompat.client;

/** Uniform locations are owned by the actual shader object, never by a reused GL ID. */
public interface ConstructProgram {
    ConstructUniforms skyweave$constructUniforms();
}
