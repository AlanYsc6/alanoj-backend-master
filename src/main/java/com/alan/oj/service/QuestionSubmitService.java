package com.alan.oj.service;

import com.alan.oj.model.dto.questionsubmit.QuestionSubmitAddRequest;
import com.alan.oj.model.dto.questionsubmit.QuestionSubmitQueryRequest;
import com.alan.oj.model.entity.QuestionSubmit;
import com.alan.oj.model.entity.User;
import com.alan.oj.model.vo.QuestionSubmitVO;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;

/**
 * 针对表【question_submit(题目提交)】的数据库操作 Service
 */
public interface QuestionSubmitService extends IService<QuestionSubmit> {

    /**
     * 题目提交
     *
     * @param questionSubmitAddRequest 提交信息
     * @param loginUser                登录用户
     * @return 提交记录 id
     */
    long doQuestionSubmit(QuestionSubmitAddRequest questionSubmitAddRequest, User loginUser);

    /**
     * 获取查询条件
     *
     * @param questionSubmitQueryRequest 查询请求
     * @return 查询包装类
     */
    QueryWrapper<QuestionSubmit> getQueryWrapper(QuestionSubmitQueryRequest questionSubmitQueryRequest);

    /**
     * 获取题目提交封装（脱敏）
     *
     * @param questionSubmit 提交记录
     * @param loginUser      登录用户
     * @return 提交视图
     */
    QuestionSubmitVO getQuestionSubmitVO(QuestionSubmit questionSubmit, User loginUser);

    /**
     * 分页获取题目提交封装（脱敏）
     *
     * @param questionSubmitPage 提交记录分页
     * @param loginUser          登录用户
     * @return 提交视图分页
     */
    Page<QuestionSubmitVO> getQuestionSubmitVOPage(Page<QuestionSubmit> questionSubmitPage, User loginUser);
}
