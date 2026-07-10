package org.ginger.im.db.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.ginger.im.db.entity.ImChatMessage;

@Mapper
public interface ImChatMessageMapper extends BaseMapper<ImChatMessage> {
}
