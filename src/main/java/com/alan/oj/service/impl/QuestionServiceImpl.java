package com.alan.oj.service.impl;

import cn.hutool.json.JSONUtil;
import com.alan.oj.model.dto.question.JudgeConfig;
import com.alan.oj.model.dto.question.JudgeCase;
import com.alan.oj.common.ErrorCode;
import com.alan.oj.constant.CommonConstant;
import com.alan.oj.exception.BusinessException;
import com.alan.oj.exception.ThrowUtils;
import com.alan.oj.mapper.QuestionMapper;
import com.alan.oj.model.dto.question.QuestionQueryRequest;
import com.alan.oj.model.entity.Question;
import com.alan.oj.model.entity.User;
import com.alan.oj.model.vo.QuestionVO;
import com.alan.oj.service.QuestionService;
import com.alan.oj.service.UserService;
import com.alan.oj.utils.SqlUtils;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import javax.annotation.Resource;
import javax.servlet.http.HttpServletRequest;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

/**
 * 针对表【question(题目)】的数据库操作 Service 实现
 */
@Service
public class QuestionServiceImpl extends ServiceImpl<QuestionMapper, Question> implements QuestionService {

    @Resource
    private UserService userService;

    /**
     * 校验题目是否合法
     */
    @Override
    public void validQuestion(Question question, boolean add) {
        if (question == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        String title = question.getTitle();
        String content = question.getContent();
        String tags = question.getTags();
        String answer = question.getAnswer();
        String judgeCase = question.getJudgeCase();
        String judgeConfig = question.getJudgeConfig();
        // 创建时，参数不能为空
        if (add) {
            ThrowUtils.throwIf(StringUtils.isAnyBlank(title, content, tags, judgeCase, judgeConfig), ErrorCode.PARAMS_ERROR);
        }
        if ((title != null && StringUtils.isBlank(title)) || (content != null && StringUtils.isBlank(content))) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "标题与内容不能为空");
        }
        if (tags != null) {
            List<String> values = JSONUtil.toList(tags, String.class);
            if (tags.length() > 1024 || values.isEmpty() || values.stream().anyMatch(StringUtils::isBlank)) {
                throw new BusinessException(ErrorCode.PARAMS_ERROR, "请填写有效标签");
            }
        }
        if (judgeCase != null) {
            List<JudgeCase> cases = JSONUtil.toList(judgeCase, JudgeCase.class);
            if (cases.isEmpty() || cases.size() > 20 || cases.stream()
                    .anyMatch(c -> c == null || c.getInput() == null || c.getOutput() == null)) {
                throw new BusinessException(ErrorCode.PARAMS_ERROR, "需要 1 至 20 组输入和输出，允许空字符串");
            }
        }
        if (judgeConfig != null) {
            JudgeConfig config = JSONUtil.toBean(judgeConfig, JudgeConfig.class);
            if (config.getTimeLimit() == null || config.getTimeLimit() < 1 || config.getTimeLimit() > 5000
                    || config.getMemoryLimit() == null || config.getMemoryLimit() < 1 || config.getMemoryLimit() > 262144) {
                throw new BusinessException(ErrorCode.PARAMS_ERROR, "时间应在 1–5000 ms，内存应在 1–262144 KB");
            }
        }
        if (StringUtils.isNotBlank(title) && title.length() > 80) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "标题过长");
        }
        if (StringUtils.isNotBlank(content) && content.length() > 8192) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "内容过长");
        }
        if (StringUtils.isNotBlank(answer) && answer.length() > 8192) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "答案过长");
        }
        if (StringUtils.isNotBlank(judgeCase) && judgeCase.length() > 8192) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "判题用例过长");
        }
        if (StringUtils.isNotBlank(judgeConfig) && judgeConfig.length() > 8192) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "判题配置过长");
        }
    }

    /**
     * 获取查询包装类
     */
    @Override
    public QueryWrapper<Question> getQueryWrapper(QuestionQueryRequest questionQueryRequest) {
        QueryWrapper<Question> queryWrapper = new QueryWrapper<>();
        if (questionQueryRequest == null) {
            return queryWrapper;
        }
        Long id = questionQueryRequest.getId();
        String title = questionQueryRequest.getTitle();
        String content = questionQueryRequest.getContent();
        List<String> tags = questionQueryRequest.getTags();
        Long userId = questionQueryRequest.getUserId();
        String sortField = questionQueryRequest.getSortField();
        String sortOrder = questionQueryRequest.getSortOrder();

        // 拼接查询条件
        queryWrapper.like(StringUtils.isNotBlank(title), "title", title);
        queryWrapper.like(StringUtils.isNotBlank(content), "content", content);
        if (!CollectionUtils.isEmpty(tags)) {
            for (String tag : tags) {
                queryWrapper.like("tags", "\"" + tag + "\"");
            }
        }
        queryWrapper.eq(ObjectUtils.isNotEmpty(id), "id", id);
        queryWrapper.eq(ObjectUtils.isNotEmpty(userId), "userId", userId);
        queryWrapper.orderBy(SqlUtils.validSortField(sortField),
                CommonConstant.SORT_ORDER_ASC.equals(sortOrder), sortField);
        return queryWrapper;
    }

    @Override
    public QuestionVO getQuestionVO(Question question, HttpServletRequest request) {
        QuestionVO questionVO = QuestionVO.objToVo(question);
        // 关联查询用户信息
        Long userId = question.getUserId();
        User user = null;
        if (userId != null && userId > 0) {
            user = userService.getById(userId);
        }
        questionVO.setUserVO(userService.getUserVO(user));
        return questionVO;
    }

    @Override
    public Page<QuestionVO> getQuestionVOPage(Page<Question> questionPage, HttpServletRequest request) {
        List<Question> questionList = questionPage.getRecords();
        Page<QuestionVO> questionVOPage = new Page<>(questionPage.getCurrent(), questionPage.getSize(),
                questionPage.getTotal());
        if (CollectionUtils.isEmpty(questionList)) {
            return questionVOPage;
        }
        // 批量关联查询用户信息
        Set<Long> userIdSet = questionList.stream()
                .map(Question::getUserId)
                .filter(java.util.Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, List<User>> userIdUserListMap = userIdSet.isEmpty() ? java.util.Collections.emptyMap()
                : userService.listByIds(userIdSet).stream().collect(Collectors.groupingBy(User::getId));
        // 填充信息
        List<QuestionVO> questionVOList = questionList.stream().map(question -> {
            QuestionVO questionVO = QuestionVO.objToVo(question);
            User user = null;
            List<User> userList = userIdUserListMap.get(question.getUserId());
            if (!CollectionUtils.isEmpty(userList)) {
                user = userList.get(0);
            }
            questionVO.setUserVO(userService.getUserVO(user));
            return questionVO;
        }).collect(Collectors.toList());
        questionVOPage.setRecords(questionVOList);
        return questionVOPage;
    }
}
