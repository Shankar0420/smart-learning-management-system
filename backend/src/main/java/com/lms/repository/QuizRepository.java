package com.lms.repository;

import com.lms.entity.Quiz;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface QuizRepository extends JpaRepository<Quiz, Long> {

    List<Quiz> findByCourseId(Long courseId);

    long countByCourseIdIn(List<Long> courseIds);

    long countByCourseIdInAndActiveTrue(List<Long> courseIds);

    @EntityGraph(attributePaths = {"course"})
    List<Quiz> findTop10ByOrderByCreatedAtDesc();
}
