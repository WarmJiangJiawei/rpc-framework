package org.ginger.im.common.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * IM 用户基本信息数据传输模型
 *
 * @author ginger
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserInfo implements Serializable {
    private String userId;
    private String username;
    private String avatar;
    private String signature;
    private Integer gender;
    private String email;
    private String mobile;
    private boolean online;
}
