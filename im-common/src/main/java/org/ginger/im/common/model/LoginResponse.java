package org.ginger.im.common.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import org.ginger.im.common.protocol.Command;
import org.ginger.im.common.protocol.Packet;

/**
 * 服务端登录响应包
 *
 * @author ginger
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LoginResponse extends Packet {

    private boolean success;
    private String message;
    private java.util.Set<String> friends;
    private java.util.List<CreateGroupResponse> groups;
    private String username;
    private String avatar;
    private java.util.List<UserInfo> friendProfiles;

    @Override
    public byte getCommand() {
        return Command.LOGIN_RESPONSE;
    }
}
