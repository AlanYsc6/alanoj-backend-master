package com.alan.oj.service.impl;

import com.alan.oj.common.ErrorCode;
import com.alan.oj.constant.CommonConstant;
import com.alan.oj.exception.BusinessException;
import com.alan.oj.exception.ThrowUtils;
import com.alan.oj.judge.SubmissionCreated;
import com.alan.oj.mapper.QuestionSubmitMapper;
import com.alan.oj.model.dto.questionsubmit.QuestionSubmitAddRequest;
import com.alan.oj.model.dto.questionsubmit.QuestionSubmitQueryRequest;
import com.alan.oj.model.entity.Question;
import com.alan.oj.model.entity.QuestionSubmit;
import com.alan.oj.model.entity.User;
import com.alan.oj.model.enums.QuestionSubmitLanguageEnum;
import com.alan.oj.model.enums.QuestionSubmitStatusEnum;
import com.alan.oj.model.vo.QuestionSubmitVO;
import com.alan.oj.model.vo.QuestionVO;
import com.alan.oj.service.QuestionService;
import com.alan.oj.service.QuestionSubmitService;
import com.alan.oj.service.UserService;
import com.alan.oj.utils.SqlUtils;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import javax.annotation.Resource;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

/**
 * 针对表【question_submit(题目提交)】的数据库操作 Service 实现
 */
@Service
public class QuestionSubmitServiceImpl extends ServiceImpl<QuestionSubmitMapper, QuestionSubmit>
        implements QuestionSubmitService {

    @Resource
    private QuestionService questionService;

    @Resource
    private UserService userService;

    @Resource
    private ApplicationEventPublisher events;

    @Transactional
    @Override
    public long doQuestionSubmit(QuestionSubmitAddRequest questionSubmitAddRequest, User loginUser) {
        // 校验编程语言是否合法
        String language = questionSubmitAddRequest.getLanguage();
        QuestionSubmitLanguageEnum languageEnum = QuestionSubmitLanguageEnum.getEnumByValue(language);
        if (languageEnum == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "编程语言错误");
        }
        ThrowUtils.throwIf(StringUtils.isBlank(questionSubmitAddRequest.getCode()), ErrorCode.PARAMS_ERROR, "代码不能为空");
        long questionId = questionSubmitAddRequest.getQuestionId();
        // 判断题目是否存在
        Question question = questionService.getById(questionId);
        ThrowUtils.throwIf(question == null, ErrorCode.NOT_FOUND_ERROR, "题目不存在");
        questionService.validQuestion(question, true);
        ThrowUtils.throwIf(questionSubmitAddRequest.getCode().getBytes(StandardCharsets.UTF_8).length > 65535,
                ErrorCode.PARAMS_ERROR, "源码超过 65535 字节");
        // 先锁题目行，与删除顺序一致；插入失败一并回滚。
        boolean updated = questionService.update(new UpdateWrapper<Question>()
                .eq("id", questionId).setSql("submitNum = submitNum + 1"));
        ThrowUtils.throwIf(!updated, ErrorCode.NOT_FOUND_ERROR);
        // 保存提交记录，初始状态为待判题
        QuestionSubmit questionSubmit = new QuestionSubmit();
        questionSubmit.setUserId(loginUser.getId());
        questionSubmit.setQuestionId(questionId);
        questionSubmit.setCode(questionSubmitAddRequest.getCode());
        questionSubmit.setLanguage(language);
        questionSubmit.setStatus(QuestionSubmitStatusEnum.WAITING.getValue());
        questionSubmit.setJudgeInfo("{}");
        boolean save = this.save(questionSubmit);
        if (!save) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "数据插入失败");
        }
        events.publishEvent(new SubmissionCreated(questionSubmit.getId()));
        return questionSubmit.getId();
    }

    /**
     * 获取查询包装类
     */
    @Override
    public QueryWrapper<QuestionSubmit> getQueryWrapper(QuestionSubmitQueryRequest questionSubmitQueryRequest) {
        QueryWrapper<QuestionSubmit> queryWrapper = new QueryWrapper<>();
        if (questionSubmitQueryRequest == null) {
            return queryWrapper;
        }
        String language = questionSubmitQueryRequest.getLanguage();
        Integer status = questionSubmitQueryRequest.getStatus();
        Long questionId = questionSubmitQueryRequest.getQuestionId();
        Long userId = questionSubmitQueryRequest.getUserId();
        String sortField = questionSubmitQueryRequest.getSortField();
        String sortOrder = questionSubmitQueryRequest.getSortOrder();

        // 拼接查询条件
        queryWrapper.eq(StringUtils.isNotBlank(language), "language", language);
        queryWrapper.eq(ObjectUtils.isNotEmpty(userId), "userId", userId);
        queryWrapper.eq(ObjectUtils.isNotEmpty(questionId), "questionId", questionId);
        queryWrapper.eq(QuestionSubmitStatusEnum.getEnumByValue(status) != null, "status", status);
        queryWrapper.orderBy(SqlUtils.validSortField(sortField),
                CommonConstant.SORT_ORDER_ASC.equals(sortOrder), sortField);
        queryWrapper.orderByDesc(!"id".equals(sortField), "id");
        return queryWrapper;
    }

    @Override
    public QuestionSubmitVO getQuestionSubmitVO(QuestionSubmit questionSubmit, User loginUser) {
        QuestionSubmitVO questionSubmitVO = toQuestionSubmitVO(questionSubmit, loginUser);
        // 关联查询题目信息（QuestionVO 已脱敏，不含 answer 与 judgeCase）
        Long questionId = questionSubmit.getQuestionId();
        if (questionId != null && questionId > 0) {
            Question question = questionService.getById(questionId);
            questionSubmitVO.setQuestionVO(QuestionVO.objToVo(question));
        }
        return questionSubmitVO;
    }

    @Override
    public Page<QuestionSubmitVO> getQuestionSubmitVOPage(Page<QuestionSubmit> questionSubmitPage, User loginUser) {
        List<QuestionSubmit> questionSubmitList = questionSubmitPage.getRecords();
        Page<QuestionSubmitVO> questionSubmitVOPage = new Page<>(questionSubmitPage.getCurrent(),
                questionSubmitPage.getSize(), questionSubmitPage.getTotal());
        if (CollectionUtils.isEmpty(questionSubmitList)) {
            return questionSubmitVOPage;
        }
        // 批量关联查询题目信息，避免逐条查询
        Set<Long> questionIdSet = questionSubmitList.stream()
                .map(QuestionSubmit::getQuestionId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, Question> questionIdQuestionMap = questionIdSet.isEmpty() ? Collections.emptyMap()
                : questionService.listByIds(questionIdSet).stream()
                        .collect(Collectors.toMap(Question::getId, question -> question, (a, b) -> a));
        List<QuestionSubmitVO> questionSubmitVOList = questionSubmitList.stream().map(questionSubmit -> {
            QuestionSubmitVO questionSubmitVO = toQuestionSubmitVO(questionSubmit, loginUser);
            Long questionId = questionSubmit.getQuestionId();
            questionSubmitVO.setQuestionVO(QuestionVO.objToVo(questionIdQuestionMap.get(questionId)));
            return questionSubmitVO;
        }).collect(Collectors.toList());
        questionSubmitVOPage.setRecords(questionSubmitVOList);
        return questionSubmitVOPage;
    }

    /**
     * 基础转换：对象转 VO，并按权限脱敏提交代码（仅本人和管理员可见）
     */
    private QuestionSubmitVO toQuestionSubmitVO(QuestionSubmit questionSubmit, User loginUser) {
        QuestionSubmitVO questionSubmitVO = QuestionSubmitVO.objToVo(questionSubmit);
        if (questionSubmitVO == null) {
            return null;
        }
        if (!questionSubmit.getUserId().equals(loginUser.getId()) && !userService.isAdmin(loginUser)) {
            questionSubmitVO.setCode(null);
            if (questionSubmitVO.getJudgeInfo() != null) {
                questionSubmitVO.getJudgeInfo().setDetail(null);
            }
        }
        return questionSubmitVO;
    }
}
