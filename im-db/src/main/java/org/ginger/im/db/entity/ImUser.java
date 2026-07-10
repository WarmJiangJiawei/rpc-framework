package org.ginger.im.db.entity;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.util.Date;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("im_user")
public class ImUser {
    @TableId
    private String userId;
    private String username;
    private String password;
    private String avatar;
    private String signature;
    private Integer gender;
    private String email;
    private String mobile;
    private Date createdTime;
}
