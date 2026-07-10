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
@TableName("im_group")
public class ImGroup {
    @TableId
    private String groupId;
    private String groupName;
    private String ownerId;
    private Date createdTime;
}
