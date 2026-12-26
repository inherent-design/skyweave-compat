/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.reflection.client;

/** Resolve version strings before touching any optional renderer classes. */
final class MirrorSupport {
    private MirrorSupport() {}

    static boolean available(String veil, String iris) {
        return ("4.6.0".equals(veil) || "4.6.1".equals(veil)) && (iris == null || "1.8.14-beta.1+mc1.21.1".equals(iris));
    }
}
