/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison;

/** Shared by early hook selection and live table recognition. No game classes. */
public final class WorkbenchProvider {
    private WorkbenchProvider() {}

    public static final String ID="visualworkbench";

    public static boolean supported(String version) {
        return "21.1.2".equals(version);
    }
}
