package com.blue.blueojbackend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.blue.blueojbackend.auth.LoginUser;
import com.blue.blueojbackend.auth.UserContext;
import com.blue.blueojbackend.common.enums.ErrorCode;
import com.blue.blueojbackend.constant.RedisConstant;
import com.blue.blueojbackend.domain.entity.Question;
import com.blue.blueojbackend.domain.entity.QuestionThumb;
import com.blue.blueojbackend.exception.BusinessException;
import com.blue.blueojbackend.mapper.QuestionThumbMapper;
import com.blue.blueojbackend.service.QuestionService;
import com.blue.blueojbackend.service.QuestionThumbService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Slf4j
@RequiredArgsConstructor
public class QuestionThumbServiceImpl extends ServiceImpl<QuestionThumbMapper, QuestionThumb>
        implements QuestionThumbService {
    private final StringRedisTemplate stringRedisTemplate;

    /**
     * 点赞 / 取消点赞。
     *
     * <p>方法里有两步写操作：插入点赞明细、更新题目点赞数。它们必须同生共死，
     * 否则会出现「明细插进去了但计数没加」这种永久不一致，所以整段放在同一个事务里。</p>
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public Boolean thumbForQuestion(Long questionId) {
        //获取当前操作用户
        LoginUser required = UserContext.getRequired();
        Long userId = required.userId();
        //创建点赞实例
        QuestionThumb questionThumb = new QuestionThumb();
        questionThumb.setQuestionId(questionId);
        questionThumb.setUserId(userId);
        //进入点赞模块
        try{
            int insertRows = this.getBaseMapper().insert(questionThumb);
            if(insertRows!=1){
                throw new BusinessException(ErrorCode.OPERATION_ERROR,"点赞失败");
            }
            //对应题目的点赞数量+1
            boolean updateSucceed = this.getBaseMapper().increaseQuestionThumbNum(questionId);
            if(!updateSucceed){
                //题目不存在或已逻辑删除，抛出去让事务回滚，不能留下孤立的点赞明细
                throw new BusinessException(ErrorCode.NOT_FOUND_ERROR,"题目不存在");
            }
            //返回点赞成功信息
            return Boolean.TRUE;
        }
        //进入取消点赞模块
        catch (DuplicateKeyException e) {
          //如果该用户已经点赞了这个题目，那么可以认为取消点赞
            int deleteRows = this.getBaseMapper()
                    .delete(new LambdaQueryWrapper<QuestionThumb>()
                    .eq(QuestionThumb::getQuestionId, questionId)
                    .eq(QuestionThumb::getUserId, userId));
            if(deleteRows!=1){
                throw new BusinessException(ErrorCode.OPERATION_ERROR,"取消点赞失败");
            }
            //返回取消点赞成功信息
            //对应题目的点赞数量减少1
            boolean updateSucceed = this.getBaseMapper().decreaseQuestionThumbNum(questionId);
            if(!updateSucceed){
                    throw new BusinessException(ErrorCode.OPERATION_ERROR,"取消点赞失败");
                }
            //返回取消点赞成功信息
            return Boolean.TRUE;
        }
    }

    private String buildThumbCacheKey(Long userId,Long questionId){
        return RedisConstant.THUMB_CACHE_KEY+userId+questionId;
    }
}
