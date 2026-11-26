package com.lms.service;

import com.lms.dto.*;
import com.lms.entity.*;
import com.lms.exception.BadRequestException;
import com.lms.exception.ConflictException;
import com.lms.exception.ForbiddenException;
import com.lms.exception.ResourceNotFoundException;
import com.lms.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class QuizService {

    private final QuizRepository quizRepository;
    private final QuizQuestionRepository quizQuestionRepository;
    private final QuizOptionRepository quizOptionRepository;
    private final QuizAttemptRepository quizAttemptRepository;
    private final CourseRepository courseRepository;
    private final UserRepository userRepository;
    private final EnrollmentService enrollmentService;

    public QuizService(QuizRepository quizRepository,
                       QuizQuestionRepository quizQuestionRepository,
                       QuizOptionRepository quizOptionRepository,
                       QuizAttemptRepository quizAttemptRepository,
                       CourseRepository courseRepository,
                       UserRepository userRepository,
                       EnrollmentService enrollmentService) {
        this.quizRepository = quizRepository;
        this.quizQuestionRepository = quizQuestionRepository;
        this.quizOptionRepository = quizOptionRepository;
        this.quizAttemptRepository = quizAttemptRepository;
        this.courseRepository = courseRepository;
        this.userRepository = userRepository;
        this.enrollmentService = enrollmentService;
    }

    public List<QuizResponse> getQuizzesByCourseId(Long courseId, String userEmail) {
        enrollmentService.checkStudentEnrollmentOrTeacherAdmin(courseId, userEmail);
        User user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with email: " + userEmail));
        boolean isTeacherOrAdmin = user.getRole() == Role.TEACHER || user.getRole() == Role.ADMIN;
        return quizRepository.findByCourseId(courseId).stream()
                .filter(q -> isTeacherOrAdmin || (q.isActive() && q.isPublished()))
                .map(q -> mapToResponse(q, isTeacherOrAdmin))
                .collect(Collectors.toList());
    }

    public QuizResponse getQuizById(Long quizId, String userEmail) {
        Quiz quiz = quizRepository.findById(quizId)
                .orElseThrow(() -> new ResourceNotFoundException("Quiz not found with id: " + quizId));

        User user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with email: " + userEmail));

        enrollmentService.checkStudentEnrollmentOrTeacherAdmin(quiz.getCourse().getId(), userEmail);

        boolean isTeacherOrAdmin = user.getRole() == Role.TEACHER || user.getRole() == Role.ADMIN;
        if (!isTeacherOrAdmin && (!quiz.isActive() || !quiz.isPublished())) {
            throw new ForbiddenException("This quiz is not currently published for student access");
        }

        // Hide correct option answers if current user is a student
        return mapToResponse(quiz, isTeacherOrAdmin);
    }

    @Transactional
    public QuizResponse createQuiz(Long courseId, QuizRequest request, String teacherEmail) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Course not found with id: " + courseId));

        enrollmentService.requireCourseTeacherOrAdmin(course, teacherEmail);
        validateSchedule(request.getStartTime(), request.getEndTime());

        Quiz quiz = new Quiz();
        quiz.setTitle(request.getTitle().trim());
        quiz.setDescription(request.getDescription());
        quiz.setCourse(course);
        quiz.setTotalMarks(request.getTotalMarks());
        quiz.setTimeLimitMinutes(request.getTimeLimitMinutes() != null ? request.getTimeLimitMinutes() : 30);
        quiz.setStartTime(request.getStartTime());
        quiz.setEndTime(request.getEndTime());
        quiz.setNegativeMarking(request.getNegativeMarking() != null ? request.getNegativeMarking() : BigDecimal.ZERO);
        boolean publishState = request.getPublished() == null || request.getPublished();
        quiz.setActive(publishState);
        quiz.setPublished(publishState);
        quiz.setSemester(request.getSemester());

        Quiz saved = quizRepository.save(quiz);
        return mapToResponse(saved, true);
    }

    @Transactional
    public QuizResponse updateQuiz(Long quizId, QuizRequest request, String teacherEmail) {
        Quiz quiz = quizRepository.findById(quizId)
                .orElseThrow(() -> new ResourceNotFoundException("Quiz not found with id: " + quizId));

        enrollmentService.requireCourseTeacherOrAdmin(quiz.getCourse(), teacherEmail);
        validateSchedule(request.getStartTime(), request.getEndTime());

        quiz.setTitle(request.getTitle().trim());
        quiz.setDescription(request.getDescription());
        if (request.getTotalMarks() > 0) {
            quiz.setTotalMarks(request.getTotalMarks());
        }
        if (request.getTimeLimitMinutes() != null) {
            quiz.setTimeLimitMinutes(request.getTimeLimitMinutes());
        }
        if (request.getStartTime() != null) {
            quiz.setStartTime(request.getStartTime());
        }
        if (request.getEndTime() != null) {
            quiz.setEndTime(request.getEndTime());
        }
        if (request.getNegativeMarking() != null) {
            quiz.setNegativeMarking(request.getNegativeMarking());
        }
        if (request.getPublished() != null) {
            quiz.setPublished(request.getPublished());
            quiz.setActive(request.getPublished());
        }
        if (request.getSemester() != null) {
            quiz.setSemester(request.getSemester());
        }

        Quiz updated = quizRepository.save(quiz);
        return mapToResponse(updated, true);
    }

    private void validateSchedule(LocalDateTime startTime, LocalDateTime endTime) {
        if (startTime != null && endTime != null && !endTime.isAfter(startTime)) {
            throw new BadRequestException("Quiz end time must be after start time");
        }
    }

    @Transactional
    public void deleteQuiz(Long quizId, String teacherEmail) {
        Quiz quiz = quizRepository.findById(quizId)
                .orElseThrow(() -> new ResourceNotFoundException("Quiz not found with id: " + quizId));

        User user = userRepository.findByEmail(teacherEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with email: " + teacherEmail));

        if (user.getRole() != Role.ADMIN && !quiz.getCourse().getTeacher().getId().equals(user.getId())) {
            throw new ForbiddenException("Only the course teacher can delete this quiz");
        }

        // Clean attempts
        quizAttemptRepository.deleteAll(quizAttemptRepository.findAll().stream()
                .filter(qa -> qa.getQuiz().getId().equals(quizId))
                .collect(Collectors.toList()));

        // Clean questions and options
        List<QuizQuestion> questions = quizQuestionRepository.findByQuizId(quizId);
        for (QuizQuestion q : questions) {
            quizOptionRepository.deleteAll(quizOptionRepository.findByQuestionId(q.getId()));
            quizQuestionRepository.delete(q);
        }

        quizRepository.delete(quiz);
    }

    @Transactional
    public QuizQuestionResponse addQuestion(Long quizId, QuizQuestionRequest request, String teacherEmail) {
        Quiz quiz = quizRepository.findById(quizId)
                .orElseThrow(() -> new ResourceNotFoundException("Quiz not found with id: " + quizId));

        User user = userRepository.findByEmail(teacherEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with email: " + teacherEmail));

        if (user.getRole() != Role.ADMIN && !quiz.getCourse().getTeacher().getId().equals(user.getId())) {
            throw new ForbiddenException("Only the course teacher can add questions to this quiz");
        }

        if (request.getOptions() == null || request.getOptions().size() < 2) {
            throw new BadRequestException("A question must have at least two options");
        }

        boolean hasCorrect = request.getOptions().stream().anyMatch(QuizOptionRequest::isCorrect);
        if (!hasCorrect) {
            throw new BadRequestException("At least one option must be marked as correct");
        }

        QuizQuestion question = new QuizQuestion();
        question.setQuestionText(request.getQuestionText());
        question.setMarks(request.getMarks());
        question.setQuiz(quiz);

        QuizQuestion savedQuestion = quizQuestionRepository.save(question);

        List<QuizOptionResponse> optionResponses = new ArrayList<>();
        for (QuizOptionRequest optReq : request.getOptions()) {
            QuizOption option = new QuizOption();
            option.setOptionText(optReq.getOptionText());
            option.setCorrect(optReq.isCorrect());
            option.setQuestion(savedQuestion);
            QuizOption savedOption = quizOptionRepository.save(option);
            optionResponses.add(new QuizOptionResponse(savedOption.getId(), savedOption.getOptionText(), savedOption.isCorrect()));
        }

        // Automatically update total marks for quiz
        int totalMarks = quizQuestionRepository.findByQuizId(quizId).stream()
                .mapToInt(QuizQuestion::getMarks)
                .sum();
        quiz.setTotalMarks(totalMarks);
        quizRepository.save(quiz);

        return new QuizQuestionResponse(savedQuestion.getId(), savedQuestion.getQuestionText(), savedQuestion.getMarks(), optionResponses);
    }

    @Transactional
    public QuizResponse togglePublishQuiz(Long quizId, String teacherEmail) {
        Quiz quiz = quizRepository.findById(quizId)
                .orElseThrow(() -> new ResourceNotFoundException("Quiz not found with id: " + quizId));

        User user = userRepository.findByEmail(teacherEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with email: " + teacherEmail));

        if (user.getRole() != Role.ADMIN && !quiz.getCourse().getTeacher().getId().equals(user.getId())) {
            throw new ForbiddenException("Only the course teacher can publish or unpublish this quiz");
        }

        quiz.setActive(!quiz.isActive());
        quiz.setPublished(quiz.isActive());
        Quiz saved = quizRepository.save(quiz);
        return mapToResponse(saved, true);
    }

    @Transactional
    public void deleteQuestion(Long questionId, String teacherEmail) {
        QuizQuestion question = quizQuestionRepository.findById(questionId)
                .orElseThrow(() -> new ResourceNotFoundException("Question not found with id: " + questionId));

        Quiz quiz = question.getQuiz();
        User user = userRepository.findByEmail(teacherEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with email: " + teacherEmail));

        if (user.getRole() != Role.ADMIN && !quiz.getCourse().getTeacher().getId().equals(user.getId())) {
            throw new ForbiddenException("Only the course teacher can delete questions from this quiz");
        }

        quizOptionRepository.deleteAll(quizOptionRepository.findByQuestionId(questionId));
        quizQuestionRepository.delete(question);

        int totalMarks = quizQuestionRepository.findByQuizId(quiz.getId()).stream()
                .mapToInt(QuizQuestion::getMarks)
                .sum();
        quiz.setTotalMarks(totalMarks);
        quizRepository.save(quiz);
    }

    @Transactional
    public QuizAttemptResponse submitQuiz(Long quizId, QuizSubmitRequest request, String studentEmail) {
        Quiz quiz = quizRepository.findById(quizId)
                .orElseThrow(() -> new ResourceNotFoundException("Quiz not found with id: " + quizId));

        User student = userRepository.findByEmail(studentEmail)
                .orElseThrow(() -> new ResourceNotFoundException("Student not found with email: " + studentEmail));

        if (student.getRole() != Role.STUDENT) {
            throw new ForbiddenException("Only students can submit quiz attempts");
        }

        if (!enrollmentService.isStudentEnrolled(student.getId(), quiz.getCourse().getId())) {
            throw new ForbiddenException("You must be enrolled in the course to submit this quiz");
        }

        if (!quiz.isActive() || !quiz.isPublished()) {
            throw new BadRequestException("This quiz is not currently published for student attempts");
        }

        LocalDateTime now = LocalDateTime.now();
        if (quiz.getStartTime() != null && now.isBefore(quiz.getStartTime())) {
            throw new BadRequestException("This quiz has not started yet");
        }
        if (quiz.getEndTime() != null && now.isAfter(quiz.getEndTime())) {
            throw new BadRequestException("The submission window for this quiz has closed");
        }

        if (quizAttemptRepository.existsByQuizIdAndStudentId(quizId, student.getId())) {
            throw new ConflictException("You have already submitted an attempt for this quiz");
        }

        // Server-side Score Calculation: NEVER trust frontend score
        List<QuizQuestion> questions = quizQuestionRepository.findByQuizId(quizId);
        if (questions.isEmpty()) {
            throw new BadRequestException("Cannot submit a quiz that has no questions");
        }

        Map<Long, QuizQuestion> questionById = questions.stream()
                .collect(Collectors.toMap(QuizQuestion::getId, q -> q));

        int totalMarks = quiz.getTotalMarks();
        if (totalMarks == 0) {
            totalMarks = questions.stream().mapToInt(QuizQuestion::getMarks).sum();
        }

        // Validate and map question ID to submitted selected option ID
        Map<Long, QuizOption> selectedOptionsByQuestion = new HashMap<>();
        if (request.getAnswers() != null) {
            for (QuizSubmitRequest.SelectedAnswer ans : request.getAnswers()) {
                if (ans.getQuestionId() == null || !questionById.containsKey(ans.getQuestionId())) {
                    throw new BadRequestException("Invalid question ID in quiz submission");
                }
                if (selectedOptionsByQuestion.containsKey(ans.getQuestionId())) {
                    throw new BadRequestException("Duplicate answer supplied for question " + ans.getQuestionId());
                }
                QuizOption option = quizOptionRepository.findById(ans.getSelectedOptionId())
                        .orElseThrow(() -> new BadRequestException("Invalid option ID selected"));
                if (!option.getQuestion().getId().equals(ans.getQuestionId())) {
                    throw new BadRequestException("Selected option does not belong to the specified question");
                }
                selectedOptionsByQuestion.put(ans.getQuestionId(), option);
            }
        }

        double rawScore = 0.0;
        double negPenalty = quiz.getNegativeMarking() != null ? quiz.getNegativeMarking().doubleValue() : 0.0;

        for (QuizQuestion question : questions) {
            QuizOption chosen = selectedOptionsByQuestion.get(question.getId());
            if (chosen != null) {
                if (chosen.isCorrect()) {
                    rawScore += question.getMarks();
                } else if (negPenalty > 0.0) {
                    rawScore -= negPenalty;
                }
            }
        }

        int calculatedScore = (int) Math.max(0L, Math.round(rawScore));

        // Save QuizAttempt in MariaDB
        QuizAttempt attempt = new QuizAttempt();
        attempt.setQuiz(quiz);
        attempt.setStudent(student);
        attempt.setScore(calculatedScore);
        attempt.setTotalMarks(totalMarks);

        QuizAttempt saved = quizAttemptRepository.save(attempt);

        double percentage = totalMarks > 0 ? (double) calculatedScore / totalMarks * 100.0 : 0.0;

        return new QuizAttemptResponse(
                saved.getId(),
                quiz.getId(),
                quiz.getTitle(),
                student.getId(),
                student.getName(),
                calculatedScore,
                totalMarks,
                Math.round(percentage * 10.0) / 10.0,
                saved.getAttemptedAt()
        );
    }

    public List<QuizAttemptResponse> getQuizAttempts(Long quizId, String userEmail) {
        Quiz quiz = quizRepository.findById(quizId)
                .orElseThrow(() -> new ResourceNotFoundException("Quiz not found with id: " + quizId));

        User user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with email: " + userEmail));

        enrollmentService.checkStudentEnrollmentOrTeacherAdmin(quiz.getCourse().getId(), userEmail);

        List<QuizAttempt> attempts;
        if (user.getRole() == Role.STUDENT) {
            attempts = quizAttemptRepository.findByQuizIdAndStudentId(quizId, user.getId());
        } else {
            // Only the course's owning teacher or admin can view attempts for this quiz
            attempts = quizAttemptRepository.findAll().stream()
                    .filter(a -> a.getQuiz().getId().equals(quizId))
                    .collect(Collectors.toList());
        }

        return attempts.stream()
                .map(this::mapAttemptToResponse)
                .collect(Collectors.toList());
    }

    public QuizResponse mapToResponse(Quiz quiz, boolean showCorrect) {
        QuizResponse response = new QuizResponse();
        response.setId(quiz.getId());
        response.setTitle(quiz.getTitle());
        response.setDescription(quiz.getDescription());
        response.setCourseId(quiz.getCourse().getId());
        response.setTotalMarks(quiz.getTotalMarks());
        response.setActive(quiz.isActive());
        response.setPublished(quiz.isPublished());
        response.setTimeLimitMinutes(quiz.getTimeLimitMinutes());
        response.setStartTime(quiz.getStartTime());
        response.setEndTime(quiz.getEndTime());
        response.setNegativeMarking(quiz.getNegativeMarking());
        response.setSemester(quiz.getSemester());
        response.setCreatedAt(quiz.getCreatedAt());

        List<QuizQuestion> questions = quizQuestionRepository.findByQuizId(quiz.getId());
        List<QuizQuestionResponse> questionResponses = questions.stream().map(q -> {
            List<QuizOption> options = quizOptionRepository.findByQuestionId(q.getId());
            List<QuizOptionResponse> optionResponses = options.stream().map(opt -> {
                // If showCorrect is false (student taking quiz), do NOT expose isCorrect
                Boolean isCorrect = showCorrect ? opt.isCorrect() : null;
                return new QuizOptionResponse(opt.getId(), opt.getOptionText(), isCorrect);
            }).collect(Collectors.toList());

            return new QuizQuestionResponse(q.getId(), q.getQuestionText(), q.getMarks(), optionResponses);
        }).collect(Collectors.toList());

        response.setQuestions(questionResponses);
        return response;
    }

    public QuizAttemptResponse mapAttemptToResponse(QuizAttempt attempt) {
        double percentage = attempt.getTotalMarks() > 0
                ? (double) attempt.getScore() / attempt.getTotalMarks() * 100.0
                : 0.0;
        return new QuizAttemptResponse(
                attempt.getId(),
                attempt.getQuiz().getId(),
                attempt.getQuiz().getTitle(),
                attempt.getStudent().getId(),
                attempt.getStudent().getName(),
                attempt.getScore(),
                attempt.getTotalMarks(),
                Math.round(percentage * 10.0) / 10.0,
                attempt.getAttemptedAt()
        );
    }
}
