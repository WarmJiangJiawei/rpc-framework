package org.ginger.im.common.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.ginger.im.common.protocol.Command;
import org.ginger.im.common.protocol.Packet;

/**
 * 账号注册响应包
 *
 * @author ginger
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RegisterResponse extends Packet {
    private boolean success;
    private String message;

    @Override
    public byte getCommand() {
        return Command.REGISTER_RESPONSE;
    }
}
