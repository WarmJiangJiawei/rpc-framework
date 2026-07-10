package org.ginger.im.common.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.ginger.im.common.protocol.Command;
import org.ginger.im.common.protocol.Packet;

/**
 * 账号注册请求包
 *
 * @author ginger
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RegisterRequest extends Packet {
    private String userId;
    private String username;
    private String password;
    private String avatar;

    @Override
    public byte getCommand() {
        return Command.REGISTER_REQUEST;
    }
}
