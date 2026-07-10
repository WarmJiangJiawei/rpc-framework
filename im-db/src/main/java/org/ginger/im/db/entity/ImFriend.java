package org.ginger.im.db.entity;

import com.baomidou.mybatisplus.annotation.IdType;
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
@TableName("im_friend")
public class ImFriend {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String userId;
    private String friendId;
    private Integer status;
    private Date createdTime;
}
