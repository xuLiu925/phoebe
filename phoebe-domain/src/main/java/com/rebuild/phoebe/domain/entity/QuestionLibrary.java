package com.rebuild.phoebe.domain.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.DynamicInsert;
import org.hibernate.annotations.DynamicUpdate;
import jakarta.persistence.Id;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import lombok.Data;

/** 模拟问答知识库条目 [P:E 存在]，数据虚构。 */
@Data
@Entity
@Table(name = "pb_question_library")
@DynamicInsert
@DynamicUpdate
public class QuestionLibrary {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String question;
    private String answer;
    private String keywords;
    private Integer pv;
    private Integer quality;
    private String channel;
}
