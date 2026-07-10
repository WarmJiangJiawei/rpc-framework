package org.ginger.im.common.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import org.ginger.im.common.protocol.Command;
import org.ginger.im.common.protocol.Packet;

/**
 * 添加好友请求包
 *
 * @author ginger
 */
@Data
@EqualsAndHashCode(callSuper = true)
@NoArgsConstructor
@AllArgsConstructor
public class AddFriendRequest extends Packet {

    private String userId;
    private String friendId;

    @Override
    public byte getCommand() {
        return Command.ADD_FRIEND_REQUEST;
    }

    public static class AddFriendRequestBuilder {
        private String userId;
        private String friendId;

        public AddFriendRequestBuilder userId(String userId) {
            this.userId = userId;
            return this;
        }

        public AddFriendRequestBuilder friendId(String friendId) {
            this.friendId = friendId;
            return this;
        }

        public AddFriendRequest build() {
            AddFriendRequest request = new AddFriendRequest();
            request.setUserId(this.userId);
            request.setFriendId(this.friendId);
            return request;
        }
    }

    public static AddFriendRequestBuilder builder() {
        return new AddFriendRequestBuilder();
    }
}
