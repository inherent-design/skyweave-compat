/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.HexFormat;

/** Reciprocal fixture identities; these files never supply a gameplay packet or actor. */
final class CanopyTrackingViewerFiles {
    static Path peer(Path root,JsonObject marker,String role)throws Exception {
        check(marker.get("canopyTrackingRole").getAsString().equals(role),"Wrong canopy tracking role");
        var peer=Path.of(marker.get("trackingPeerRoot").getAsString()).toRealPath();
        check(!peer.equals(root.toRealPath()),"Tracking peers must be distinct");
        var other=json(peer.resolve("wingsuit-client-fixture.json"));
        check(other.get("owner").getAsString().equals("skyweave-canopy-session")
                && other.get("canopyTrackingRole").getAsString().equals(role.equals("primary")?"viewer":"primary")
                && Path.of(other.get("trackingPeerRoot").getAsString()).toRealPath().equals(root.toRealPath())
                && other.get("trackingNonce").equals(marker.get("trackingNonce"))
                && other.get("tcpPort").equals(marker.get("tcpPort"))
                && other.get("inputs").equals(marker.get("inputs")),"Unmatched native canopy tracking peer");
        return peer;
    }
    static JsonObject descriptor(Path root,JsonObject marker)throws Exception {
        var out=new JsonObject();out.addProperty("root",root.toRealPath().toString());out.add("trackingNonce",marker.get("trackingNonce"));out.add("productSha256",marker.get("productSha256"));return out;
    }
    static JsonObject read(Path file,Path expected,JsonObject marker)throws Exception {
        var out=json(file);check(Path.of(out.get("root").getAsString()).toRealPath().equals(expected.toRealPath())
                && out.get("trackingNonce").equals(marker.get("trackingNonce")) && out.get("productSha256").equals(marker.get("productSha256")),"Unmatched canopy tracking receipt");return out;
    }
    static JsonObject json(Path file)throws Exception {check(!Files.isSymbolicLink(file) && Files.size(file)<1048576,"Invalid tracking receipt file");return JsonParser.parseString(Files.readString(file)).getAsJsonObject();}
    static void publish(Path file,JsonObject out)throws Exception {var temp=file.resolveSibling(file.getFileName()+".pending");Files.writeString(temp,out.toString());Files.move(temp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}
    static String hash(Path file)throws Exception{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file)));}
    private static void check(boolean condition,String message){if(!condition)throw new AssertionError(message);}
}
