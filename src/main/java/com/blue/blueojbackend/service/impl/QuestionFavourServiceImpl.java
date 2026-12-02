package com.blue.blueojbackend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.blue.blueojbackend.auth.LoginUser;
import com.blue.blueojbackend.auth.UserContext;
import com.blue.blueojbackend.common.enums.ErrorCode;
import com.blue.blueojbackend.constant.RedisConstant;
import com.blue.blueojbackend.domain.entity.Question;
import com.blue.blueojbackend.domain.entity.QuestionFavour;
import com.blue.blueojbackend.domain.entity.QuestionThumb;
import com.blue.blueojbackend.exception.BusinessException;
import com.blue.blueojbackend.mapper.QuestionFavourMapper;
import com.blue.blueojbackend.service.QuestionFavourService;
import com.blue.blueojbackend.service.QuestionService;
import com.blue.blueojbackend.service.QuestionThumbService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Slf4j
@RequiredArgsConstructor
public class QuestionFavourServiceImpl extends ServiceImpl<QuestionFavourMapper, QuestionFavour>
        implements QuestionFavourService {

    private final StringRedisTemplate stringRedisTemplate;
    private final QuestionService questionService;
    private final QuestionThumbService questionThumbService;

    /**
     * 收藏 / 取消收藏。
     *
     * <p>和点赞一样是「明细 + 计数」两步写，必须放在同一个事务里，
     * 否则计数更新失败时明细已经落库，数据就再也对不上了。</p>
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public Boolean favourForQuestion(Long questionId) {
        //获取当前操作用户
        LoginUser required = UserContext.getRequired();
        Long userId = required.userId();
        //创建收藏实例
        QuestionFavour questionFavour = new QuestionFavour();
        questionFavour.setQuestionId(questionId);
        questionFavour.setUserId(userId);
        //直接进行插入操作，然后捕捉对应的异常即可
        try{
            //执行收藏操作
            int insertRows = this.getBaseMapper().insert(questionFavour);
            if(insertRows!=1){
                throw new BusinessException(ErrorCode.OPERATION_ERROR,"收藏失败");
            }
            //收藏数量加1
            boolean updateSucceed = this.getBaseMapper().increaseQuestinFavourNum(questionId);
            if(!updateSucceed){
                //题目不存在或已逻辑删除，回滚掉上面那条收藏明细
                throw new BusinessException(ErrorCode.NOT_FOUND_ERROR,"题目不存在");
            }
            //返回收藏成功信息
            return Boolean.TRUE;
        } catch (DuplicateKeyException e) {
            //如果用户已经收藏了这个题目，那么认为是取消这个题目的收藏,执行删除操作
            int deleteRows = this.getBaseMapper().delete(new LambdaQueryWrapper<QuestionFavour>()
                            .eq(QuestionFavour::getQuestionId, questionId)
                            .eq(QuestionFavour::getUserId, userId));
            if(deleteRows!=1){
                throw new BusinessException(ErrorCode.OPERATION_ERROR,"取消收藏失败");
            }
            //对应题目收藏数量减1
            boolean updateSucceed = this.getBaseMapper().decreaseQuestionFavourNum(questionId);
            if(!updateSucceed){
                throw new BusinessException(ErrorCode.OPERATION_ERROR,"取消收藏失败");
            }
            //返回取消收藏信息
            return Boolean.TRUE;
        }
    }

    private String buildFavourCacheKey(Long userId,Long questionId){
        return RedisConstant.FAVOUR_CACHE_KEY+userId+questionId;
    }
}
