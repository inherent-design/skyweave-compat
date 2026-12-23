/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison;

import net.minecraft.network.chat.Component;

/** Read-only room navigation belongs to the operator following the links. */
public enum AuthorReply {
    RESULT("skyweave_prison.authoring.result", true),
    GUIDE("skyweave_prison.authoring.guide", false);

    private final String key;
    final boolean informAdmins;

    AuthorReply(String key, boolean informAdmins) {
        this.key = key;
        this.informAdmins = informAdmins;
    }

    public String key() { return key; }

    Component message(Component body) {
        return Component.translatable(key, body);
    }
}
