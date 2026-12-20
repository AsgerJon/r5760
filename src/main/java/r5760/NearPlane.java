package r5760;

/**
 * The near plane of one frame.
 *
 * @param distance the near distance
 * @param bobbing the part of the view bobbing that is kept, from 0 to 1
 */
public record NearPlane(float distance, float bobbing) {
}
