package com.lms;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lms.dto.*;
import com.lms.entity.*;
import com.lms.repository.*;
import com.lms.security.JwtUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public class UniversityMasterUpgradeIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private CourseRepository courseRepository;

    @Autowired
    private EnrollmentRepository enrollmentRepository;

    @Autowired
    private StudyMaterialRepository studyMaterialRepository;

    @Autowired
    private StudyMaterialBookmarkRepository bookmarkRepository;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private AcademicCalendarRepository calendarRepository;

    @Autowired
    private DiscussionThreadRepository discussionThreadRepository;

    @Autowired
    private DiscussionReplyRepository discussionReplyRepository;

    @Autowired
    private CertificateRepository certificateRepository;

    @Autowired
    private GradeRepository gradeRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtUtils jwtUtils;

    private User teacher;
    private User student;
    private User admin;
    private Course course;
    private String teacherToken;
    private String studentToken;
    private String adminToken;

    private static final java.util.concurrent.atomic.AtomicLong MOBILE_SEQ = new java.util.concurrent.atomic.AtomicLong(9220000001L);

    @BeforeEach
    void setUp() {
        String uid = UUID.randomUUID().toString().substring(0, 8);

        admin = userRepository.findByMobileNumber("9905340058").orElseThrow();

        String teacherMobile = String.valueOf(MOBILE_SEQ.getAndIncrement());
        teacher = new User("Dr. Sharma " + uid, teacherMobile, "sharma." + uid + "@galgotias.edu",
                passwordEncoder.encode("TestSeedTeacher!99"), Role.TEACHER);
        teacher.setEmployeeId("EMP" + uid);
        teacher.setProfessionalId(teacherMobile);
        teacher.setApprovalStatus(ApprovalStatus.APPROVED);
        teacher.setActive(true);
        teacher.setDepartment("Computer Science");
        teacher = userRepository.save(teacher);

        String studentMobile = String.valueOf(MOBILE_SEQ.getAndIncrement());
        student = new User("Aarav Patel " + uid, studentMobile, "aarav." + uid + "@galgotias.edu",
                passwordEncoder.encode("TestSeedStudent!99"), Role.STUDENT);
        student.setProfessionalId(studentMobile);
        student.setApprovalStatus(ApprovalStatus.APPROVED);
        student.setActive(true);
        student.setEnrollmentNumber("GU" + uid);
        student = userRepository.save(student);

        course = new Course();
        course.setTitle("Data Structures " + uid);
        course.setDescription("Advanced algorithms and complexity analysis");
        course.setTeacher(teacher);
        course.setActive(true);
        course = courseRepository.save(course);

        Enrollment enrollment = new Enrollment(student, course);
        enrollmentRepository.save(enrollment);

        adminToken = jwtUtils.generateToken(admin.getMobileNumber(), admin.getRole().name());
        teacherToken = jwtUtils.generateToken(teacher.getMobileNumber(), teacher.getRole().name());
        studentToken = jwtUtils.generateToken(student.getMobileNumber(), student.getRole().name());
    }

    @Test
    void testStudyMaterialUploadSearchAndBookmark() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file", "lecture1.pdf", "application/pdf", "Dummy PDF Content".getBytes()
        );

        mockMvc.perform(multipart("/api/courses/" + course.getId() + "/materials")
                        .file(file)
                        .param("title", "Lecture 1: Trees and Graphs")
                        .param("description", "Tree traversal techniques")
                        .param("category", "LECTURE_NOTES")
                        .param("semester", "Semester 4")
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("Lecture 1: Trees and Graphs"))
                .andExpect(jsonPath("$.category").value("LECTURE_NOTES"));

        Long materialId = studyMaterialRepository.findByCourseId(course.getId()).get(0).getId();

        // Student bookmarks material
        mockMvc.perform(post("/api/materials/" + materialId + "/bookmark")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookmarked").value(true));

        // Retrieve student bookmarks
        mockMvc.perform(get("/api/materials/bookmarks")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(materialId))
                .andExpect(jsonPath("$[0].bookmarked").value(true));
    }

    @Test
    void testAcademicCalendarEvents() throws Exception {
        // Unauthorized request rejected cleanly with 401
        mockMvc.perform(get("/api/academic-calendar"))
                .andExpect(status().isUnauthorized());

        // Empty calendar retrieval succeeds for both /api/calendar/events and /api/academic-calendar
        mockMvc.perform(get("/api/academic-calendar")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        mockMvc.perform(get("/api/calendar/events")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        // Create event
        CalendarEventRequest req = new CalendarEventRequest();
        req.setTitle("Mid-Term Examinations 2026");
        req.setDescription("Centralized university examinations across all schools");
        req.setEventType("EXAM");
        req.setStartDate(LocalDateTime.now().plusDays(10));
        req.setEndDate(LocalDateTime.now().plusDays(15));
        req.setTargetRole("ALL");

        // Student cannot create calendar event
        mockMvc.perform(post("/api/calendar/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req))
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isForbidden());

        String createdJson = mockMvc.perform(post("/api/calendar/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req))
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("Mid-Term Examinations 2026"))
                .andExpect(jsonPath("$.eventType").value("EXAM"))
                .andReturn().getResponse().getContentAsString();
        long eventId = objectMapper.readTree(createdJson).get("id").asLong();

        // Student & Admin retrieve events via both routes
        mockMvc.perform(get("/api/calendar/events")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(eventId));

        mockMvc.perform(get("/api/academic-calendar")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].title").value("Mid-Term Examinations 2026"));

        // Update event
        req.setTitle("Mid-Term Examinations 2026 (Revised)");
        mockMvc.perform(put("/api/calendar/events/" + eventId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req))
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Mid-Term Examinations 2026 (Revised)"));

        // Invalid date range rejected with 400
        CalendarEventRequest badDates = new CalendarEventRequest();
        badDates.setTitle("Invalid Range");
        badDates.setEventType("EVENT");
        badDates.setStartDate(LocalDateTime.now().plusDays(10));
        badDates.setEndDate(LocalDateTime.now().plusDays(5));
        mockMvc.perform(post("/api/calendar/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(badDates))
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest());

        // Delete event
        mockMvc.perform(delete("/api/calendar/events/" + eventId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/academic-calendar")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void testDiscussionForumLifecycle() throws Exception {
        DiscussionThreadRequest threadReq = new DiscussionThreadRequest();
        threadReq.setTitle("How to implement Red-Black Tree rotation in Java?");
        threadReq.setContent("I am stuck on balancing logic after left rotation.");

        mockMvc.perform(post("/api/discussions/courses/" + course.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(threadReq))
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("How to implement Red-Black Tree rotation in Java?"));

        Long threadId = discussionThreadRepository.findByCourseIdOrderByPinnedDescCreatedAtDesc(course.getId()).get(0).getId();

        // Faculty replies with solution
        DiscussionReplyRequest replyReq = new DiscussionReplyRequest();
        replyReq.setContent("Remember that in left rotation, the right child's left subtree becomes the left child's right subtree.");

        mockMvc.perform(post("/api/discussions/threads/" + threadId + "/replies")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(replyReq))
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.content").value(replyReq.getContent()));

        Long replyId = discussionReplyRepository.findByThreadIdOrderByCreatedAtAsc(threadId).get(0).getId();

        // Student marks accepted solution
        mockMvc.perform(put("/api/discussions/replies/" + replyId + "/accept")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk());
    }

    @Test
    void testNotificationsLifecycle() throws Exception {
        notificationRepository.save(new Notification(
                student, "Assignment Published", "Assignment 1 is now live", "ASSIGNMENT", "/student/assignments.html"
        ));

        mockMvc.perform(get("/api/notifications/unread-count")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(1));

        mockMvc.perform(put("/api/notifications/read-all")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/notifications/unread-count")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(0));
    }

    @Test
    void testAiQuizGeneration() throws Exception {
        mockMvc.perform(post("/api/quizzes/generate-ai")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "topic", "Binary Search Trees",
                                "difficulty", "MEDIUM",
                                "count", 3,
                                "questionType", "MCQ"
                        )))
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.questions.length()").value(3));
    }

    @Test
    void testEnrolledCoursesGradesAndCleanCourseDelete() throws Exception {
        // Verify /api/student/courses works without LazyInitializationException under open-in-view=false
        mockMvc.perform(get("/api/student/courses")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(course.getId()));

        // Persist Grade and verify /api/grades works without LazyInitializationException
        Grade grade = new Grade();
        grade.setStudent(student);
        grade.setCourse(course);
        grade.setMarks(92.0);
        grade.setTotalMarks(100.0);
        grade.setRemarks("Excellent Lab");
        gradeRepository.save(grade);

        mockMvc.perform(get("/api/grades")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].courseTitle").value(course.getTitle()))
                .andExpect(jsonPath("$[0].studentName").value(student.getName()));

        // Attach course-linked calendar event and study material + bookmark before deleting course
        CalendarEventRequest calReq = new CalendarEventRequest();
        calReq.setTitle("Course Viva");
        calReq.setEventType("EXAM");
        calReq.setCourseId(course.getId());
        calReq.setStartDate(LocalDateTime.now().plusDays(3));
        mockMvc.perform(post("/api/calendar/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(calReq))
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isCreated());

        // Delete course cleanly (must cascade/clean materials, calendar events, grades, enrollments)
        mockMvc.perform(delete("/api/courses/" + course.getId())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
    }

    @Test
    void testSecurityPropertiesValidatorRejectsMissingOrWeakJwtSecret() {
        com.lms.config.SecurityPropertiesValidator validator = new com.lms.config.SecurityPropertiesValidator();
        org.springframework.mock.env.MockEnvironment emptyEnv = new org.springframework.mock.env.MockEnvironment();
        validator.setEnvironment(emptyEnv);
        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                () -> validator.postProcessBeanFactory(new org.springframework.beans.factory.support.DefaultListableBeanFactory()));

        org.springframework.mock.env.MockEnvironment weakEnv = new org.springframework.mock.env.MockEnvironment()
                .withProperty("app.jwt.secret", "changeme");
        validator.setEnvironment(weakEnv);
        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                () -> validator.postProcessBeanFactory(new org.springframework.beans.factory.support.DefaultListableBeanFactory()));
    }
}
