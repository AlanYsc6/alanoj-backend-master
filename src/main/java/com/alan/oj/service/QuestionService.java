package com.alan.oj.service;

import com.alan.oj.model.dto.question.QuestionQueryRequest;
import com.alan.oj.model.entity.Question;
import com.alan.oj.model.vo.QuestionVO;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import javax.servlet.http.HttpServletRequest;

/**
 * 针对表【question(题目)】的数据库操作 Service
 */
public interface QuestionService extends IService<Question> {

    /**
     * 校验题目是否合法
     *
     * @param question 题目
     * @param add      是否为创建操作
     */
    void validQuestion(Question question, boolean add);

    /**
     * 获取查询条件
     *
     * @param questionQueryRequest 查询请求
     * @return 查询包装类
     */
    QueryWrapper<Question> getQueryWrapper(QuestionQueryRequest questionQueryRequest);

    /**
     * 获取题目封装
     *
     * @param question 题目
     * @param request  请求
     * @return 题目视图
     */
    QuestionVO getQuestionVO(Question question, HttpServletRequest request);

    /**
     * 分页获取题目封装
     *
     * @param questionPage 题目分页
     * @param request      请求
     * @return 题目视图分页
     */
    Page<QuestionVO> getQuestionVOPage(Page<Question> questionPage, HttpServletRequest request);
}
