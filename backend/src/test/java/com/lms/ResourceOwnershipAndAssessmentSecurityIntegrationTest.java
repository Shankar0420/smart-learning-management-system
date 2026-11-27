package com.lms;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lms.dto.*;
import com.lms.entity.*;
import com.lms.entity.Module;
import com.lms.repository.*;
import com.lms.security.JwtUtils;
import com.lms.service.FileStorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
public class ResourceOwnershipAndAssessmentSecurityIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private CourseRepository courseRepository;
    @Autowired private ModuleRepository moduleRepository;
    @Autowired private LessonRepository lessonRepository;
    @Autowired private EnrollmentRepository enrollmentRepository;
    @Autowired private GradeRepository gradeRepository;
    @Autowired private QuizOptionRepository quizOptionRepository;
    @Autowired private QuizQuestionRepository quizQuestionRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtUtils jwtUtils;
    @Autowired private FileStorageService fileStorageService;
    @Autowired private QuizRepository quizRepository;
    @Autowired private QuizAttemptRepository quizAttemptRepository;
    @Autowired private AssignmentRepository assignmentRepository;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private com.lms.service.NotificationService notificationService;

    private User teacherA;
    private User teacherB;
    private User studentEnrolled;
    private User studentOutsider;
    private Course courseA;
    private Course courseB;
    private Lesson lessonA;

    private String teacherAToken;
    private String teacherBToken;
    private String enrolledToken;
    private String outsiderToken;

    private static final java.util.concurrent.atomic.AtomicLong MOBILE_SEQ = new java.util.concurrent.atomic.AtomicLong(9230000001L);

    @BeforeEach
    void setUp() {
        String uid = UUID.randomUUID().toString().substring(0, 8);

        String facAMob = String.valueOf(MOBILE_SEQ.getAndIncrement());
        teacherA = new User("Prof A " + uid, facAMob, "fac." + uid + "@lms.com", passwordEncoder.encode("FacPass!2026"), Role.TEACHER);
        teacherA.setEmployeeId("EMPA-" + uid);
        teacherA.setProfessionalId(facAMob);
        teacherA.setApprovalStatus(ApprovalStatus.APPROVED);
        teacherA.setActive(true);
        teacherA = userRepository.save(teacherA);

        // Intentionally share email & mobile prefix to catch substring-search IDOR bugs
        String facBMob = String.valueOf(MOBILE_SEQ.getAndIncrement());
        teacherB = new User("Prof B " + uid, facBMob, "fac." + uid + ".other@lms.com", passwordEncoder.encode("FacPass!2026"), Role.TEACHER);
        teacherB.setEmployeeId("EMPB-" + uid);
        teacherB.setProfessionalId(facBMob);
        teacherB.setApprovalStatus(ApprovalStatus.APPROVED);
        teacherB.setActive(true);
        teacherB = userRepository.save(teacherB);

        String stuInMob = String.valueOf(MOBILE_SEQ.getAndIncrement());
        studentEnrolled = new User("Enrolled Stu " + uid, stuInMob, "stuin." + uid + "@lms.com", passwordEncoder.encode("StuPass!2026"), Role.STUDENT);
        studentEnrolled.setProfessionalId(stuInMob);
        studentEnrolled.setApprovalStatus(ApprovalStatus.APPROVED);
        studentEnrolled.setActive(true);
        studentEnrolled = userRepository.save(studentEnrolled);

        String stuOutMob = String.valueOf(MOBILE_SEQ.getAndIncrement());
        studentOutsider = new User("Outsider Stu " + uid, stuOutMob, "stuout." + uid + "@lms.com", passwordEncoder.encode("StuPass!2026"), Role.STUDENT);
        studentOutsider.setProfessionalId(stuOutMob);
        studentOutsider.setApprovalStatus(ApprovalStatus.APPROVED);
        studentOutsider.setActive(true);
        studentOutsider = userRepository.save(studentOutsider);

        courseA = new Course();
        courseA.setTitle("Security Engineering " + uid);
        courseA.setDescription("AppSec course");
        courseA.setTeacher(teacherA);
        courseA.setActive(true);
        courseA = courseRepository.save(courseA);

        Module modA = new Module();
        modA.setTitle("Module 1");
        modA.setCourse(courseA);
        modA.setOrderIndex(1);
        modA = moduleRepository.save(modA);

        lessonA = new Lesson();
        lessonA.setTitle("Lesson 1");
        lessonA.setContent("Content 1");
        lessonA.setModule(modA);
        lessonA.setOrderIndex(1);
        lessonA = lessonRepository.save(lessonA);

        courseB = new Course();
        courseB.setTitle("Distributed Systems " + uid);
        courseB.setDescription("Other teacher course");
        courseB.setTeacher(teacherB);
        courseB.setActive(true);
        courseB = courseRepository.save(courseB);

        enrollmentRepository.save(new Enrollment(studentEnrolled, courseA));
        enrollmentRepository.save(new Enrollment(studentOutsider, courseB));

        teacherAToken = jwtUtils.generateToken(teacherA.getMobileNumber(), "TEACHER", teacherA.getTokenVersion());
        teacherBToken = jwtUtils.generateToken(teacherB.getMobileNumber(), "TEACHER", teacherB.getTokenVersion());
        enrolledToken = jwtUtils.generateToken(studentEnrolled.getMobileNumber(), "STUDENT", studentEnrolled.getTokenVersion());
        outsiderToken = jwtUtils.generateToken(studentOutsider.getMobileNumber(), "STUDENT", studentOutsider.getTokenVersion());
    }

    @Test
    void testFacultyDocumentIsolationAndExactLookupPreventsIdor() throws Exception {
        MockMultipartFile docFile = new MockMultipartFile("file", "cv_prof_a.pdf", "application/pdf", "Faculty A CV".getBytes());

        MvcResult uploadRes = mockMvc.perform(multipart("/api/faculty/documents")
                        .file(docFile)
                        .param("documentType", "RESUME")
                        .param("title", "Prof A Official CV")
                        .header("Authorization", "Bearer " + teacherAToken))
                .andExpect(status().isCreated())
                .andReturn();

        Long docId = objectMapper.readTree(uploadRes.getResponse().getContentAsString()).get("id").asLong();

        // Teacher B (whose email starts with teacherA's prefix) gets ONLY own docs (0), never Teacher A's docs
        mockMvc.perform(get("/api/faculty/documents")
                        .header("Authorization", "Bearer " + teacherBToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        // Teacher B cannot preview, download, or delete Teacher A's document
        mockMvc.perform(get("/api/faculty/documents/" + docId + "/download")
                        .header("Authorization", "Bearer " + teacherBToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/faculty/documents/" + docId + "/preview")
                        .header("Authorization", "Bearer " + teacherBToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/faculty/documents/" + docId)
                        .header("Authorization", "Bearer " + teacherBToken))
                .andExpect(status().isForbidden());

        // Student cannot access /api/faculty/me or /api/faculty/documents
        mockMvc.perform(get("/api/faculty/me")
                        .header("Authorization", "Bearer " + enrolledToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void testAttendanceOwnershipAndStudentRecordIsolation() throws Exception {
        AttendanceRecordRequest r1 = new AttendanceRecordRequest();
        r1.setStudentId(studentEnrolled.getId());
        r1.setStatus(AttendanceStatus.PRESENT);
        r1.setRemarks("Present on time");

        AttendanceSessionRequest req = new AttendanceSessionRequest();
        req.setSessionDate(LocalDate.now());
        req.setTopic("JWT Security Lecture");
        req.setRecords(List.of(r1));

        MvcResult sessionRes = mockMvc.perform(post("/api/attendance/courses/" + courseA.getId() + "/sessions")
                        .header("Authorization", "Bearer " + teacherAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();

        Long sessionId = objectMapper.readTree(sessionRes.getResponse().getContentAsString()).get("id").asLong();

        // Unrelated student cannot read course A attendance
        mockMvc.perform(get("/api/attendance/courses/" + courseA.getId() + "/sessions")
                        .header("Authorization", "Bearer " + outsiderToken))
                .andExpect(status().isForbidden());

        // Unrelated teacher B cannot read or modify course A attendance
        mockMvc.perform(get("/api/attendance/courses/" + courseA.getId() + "/sessions")
                        .header("Authorization", "Bearer " + teacherBToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/attendance/sessions/" + sessionId)
                        .header("Authorization", "Bearer " + teacherBToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/attendance/sessions/" + sessionId + "/records/" + studentEnrolled.getId())
                        .param("status", "ABSENT")
                        .header("Authorization", "Bearer " + teacherBToken))
                .andExpect(status().isForbidden());

        // Enrolled student sees ONLY own record in session
        mockMvc.perform(get("/api/attendance/courses/" + courseA.getId() + "/sessions")
                        .header("Authorization", "Bearer " + enrolledToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].records", hasSize(1)))
                .andExpect(jsonPath("$[0].records[0].studentId").value(studentEnrolled.getId()));

        // Marking attendance for an unenrolled student is rejected
        AttendanceRecordRequest invalidStudent = new AttendanceRecordRequest();
        invalidStudent.setStudentId(studentOutsider.getId());
        invalidStudent.setStatus(AttendanceStatus.PRESENT);

        AttendanceSessionRequest badReq = new AttendanceSessionRequest();
        badReq.setSessionDate(LocalDate.now().plusDays(1));
        badReq.setTopic("Invalid Roster Check");
        badReq.setRecords(List.of(invalidStudent));

        mockMvc.perform(post("/api/attendance/courses/" + courseA.getId() + "/sessions")
                        .header("Authorization", "Bearer " + teacherAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(badReq)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void testGradesAndAnnouncementsAndProgressAndCertificateIsolation() throws Exception {
        // Teacher B creates a grade for course B
        Grade gradeB = new Grade();
        gradeB.setStudent(studentOutsider);
        gradeB.setCourse(courseB);
        gradeB.setMarks(92.0);
        gradeB.setTotalMarks(100.0);
        gradeB.setRemarks("Course B Top Score");
        gradeRepository.save(gradeB);

        // Teacher A querying /api/grades MUST NOT see Course B grades
        MvcResult gradeRes = mockMvc.perform(get("/api/grades")
                        .header("Authorization", "Bearer " + teacherAToken))
                .andExpect(status().isOk())
                .andReturn();
        assertFalse(gradeRes.getResponse().getContentAsString().contains("Course B Top Score"),
                "Teacher A must not see grades from Teacher B's course");

        // Outsider cannot read Course A announcements
        mockMvc.perform(get("/api/announcements/course/" + courseA.getId())
                        .header("Authorization", "Bearer " + outsiderToken))
                .andExpect(status().isForbidden());

        // Outsider cannot view Course A progress or generate certificate
        mockMvc.perform(get("/api/courses/" + courseA.getId() + "/progress")
                        .header("Authorization", "Bearer " + outsiderToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/certificates/courses/" + courseA.getId() + "/generate")
                        .header("Authorization", "Bearer " + outsiderToken))
                .andExpect(status().isForbidden());

        // Enrolled student with incomplete lessons cannot claim certificate yet
        mockMvc.perform(post("/api/certificates/courses/" + courseA.getId() + "/generate")
                        .header("Authorization", "Bearer " + enrolledToken))
                .andExpect(status().isBadRequest());

        // Complete the only lesson -> now 100% -> certificate generation succeeds
        mockMvc.perform(post("/api/lessons/" + lessonA.getId() + "/complete")
                        .header("Authorization", "Bearer " + enrolledToken))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/certificates/courses/" + courseA.getId() + "/generate")
                        .header("Authorization", "Bearer " + enrolledToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.certificateCode").isNotEmpty());
    }

    @Test
    void testStudyMaterialPublishedFlagAndPathTraversalGuard() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "draft_notes.pdf", "application/pdf", "Draft Secret".getBytes());
        MvcResult upRes = mockMvc.perform(multipart("/api/courses/" + courseA.getId() + "/materials")
                        .file(file)
                        .param("title", "Unpublished Draft")
                        .header("Authorization", "Bearer " + teacherAToken))
                .andExpect(status().isCreated())
                .andReturn();
        Long matId = objectMapper.readTree(upRes.getResponse().getContentAsString()).get("id").asLong();

        // Mark unpublished
        mockMvc.perform(put("/api/materials/" + matId)
                        .header("Authorization", "Bearer " + teacherAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"published\": false}"))
                .andExpect(status().isOk());

        // Enrolled student must NOT see or download/bookmark unpublished material
        mockMvc.perform(get("/api/courses/" + courseA.getId() + "/materials")
                        .header("Authorization", "Bearer " + enrolledToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        mockMvc.perform(get("/api/materials/" + matId + "/download")
                        .header("Authorization", "Bearer " + enrolledToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/materials/" + matId + "/bookmark")
                        .header("Authorization", "Bearer " + enrolledToken))
                .andExpect(status().isForbidden());

        // Path traversal rejected by FileStorageService
        assertThrows(Exception.class, () -> fileStorageService.loadFileAsResource("materials", "../../etc/passwd"));
    }

    @Test
    void testQuizAssessmentAuthorizationIntegrityNegativeMarkingAndDuplicatePrevention() throws Exception {
        // Teacher A creates published quiz with negative marking
        QuizRequest quizReq = new QuizRequest();
        quizReq.setTitle("Secure Assessment");
        quizReq.setNegativeMarking(new BigDecimal("1.00"));
        quizReq.setTimeLimitMinutes(15);

        MvcResult qRes = mockMvc.perform(post("/api/courses/" + courseA.getId() + "/quizzes")
                        .header("Authorization", teacherAToken.startsWith("Bearer ") ? teacherAToken : "Bearer " + teacherAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(quizReq)))
                .andExpect(status().isCreated())
                .andReturn();
        Long quizId = objectMapper.readTree(qRes.getResponse().getContentAsString()).get("id").asLong();

        // Add Question 1 (4 marks) & Question 2 (4 marks)
        QuizQuestionRequest qq1 = new QuizQuestionRequest();
        qq1.setQuestionText("Q1: Which algorithm enforces BCrypt hashing?");
        qq1.setMarks(4);
        qq1.setOptions(List.of(new QuizOptionRequest("BCryptPasswordEncoder", true), new QuizOptionRequest("MD5", false)));

        MvcResult qq1Res = mockMvc.perform(post("/api/quizzes/" + quizId + "/questions")
                        .header("Authorization", "Bearer " + teacherAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(qq1)))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode qq1Json = objectMapper.readTree(qq1Res.getResponse().getContentAsString());
        Long q1Id = qq1Json.get("id").asLong();
        Long q1CorrectOpt = qq1Json.get("options").get(0).get("id").asLong();
        Long q1WrongOpt = qq1Json.get("options").get(1).get("id").asLong();

        QuizQuestionRequest qq2 = new QuizQuestionRequest();
        qq2.setQuestionText("Q2: TLS encrypts data in transit?");
        qq2.setMarks(4);
        qq2.setOptions(List.of(new QuizOptionRequest("True", true), new QuizOptionRequest("False", false)));

        MvcResult qq2Res = mockMvc.perform(post("/api/quizzes/" + quizId + "/questions")
                        .header("Authorization", "Bearer " + teacherAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(qq2)))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode qq2Json = objectMapper.readTree(qq2Res.getResponse().getContentAsString());
        Long q2Id = qq2Json.get("id").asLong();
        Long q2WrongOpt = qq2Json.get("options").get(1).get("id").asLong();

        // 1. Unrelated Teacher B cannot view attempts or update quiz
        mockMvc.perform(get("/api/quizzes/" + quizId + "/attempts")
                        .header("Authorization", "Bearer " + teacherBToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/quizzes/" + quizId + "/publish")
                        .header("Authorization", "Bearer " + teacherBToken))
                .andExpect(status().isForbidden());

        // 2. Outsider student cannot access or submit quiz
        mockMvc.perform(get("/api/quizzes/" + quizId)
                        .header("Authorization", "Bearer " + outsiderToken))
                .andExpect(status().isForbidden());

        // 3. Enrolled student view hides answers
        MvcResult stuView = mockMvc.perform(get("/api/quizzes/" + quizId)
                        .header("Authorization", "Bearer " + enrolledToken))
                .andExpect(status().isOk())
                .andReturn();
        assertFalse(stuView.getResponse().getContentAsString().contains("\"correct\":true"));

        // 4. Tampered submission (mismatched option from Q2 attached to Q1) rejected with 400
        QuizSubmitRequest tampered = new QuizSubmitRequest(List.of(
                new QuizSubmitRequest.SelectedAnswer(q1Id, q2WrongOpt)
        ));
        mockMvc.perform(post("/api/quizzes/" + quizId + "/submit")
                        .header("Authorization", "Bearer " + enrolledToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(tampered)))
                .andExpect(status().isBadRequest());

        // 5. Valid submission with 1 right (+4) and 1 wrong (-1) = 3 marks server-calculated
        QuizSubmitRequest valid = new QuizSubmitRequest(List.of(
                new QuizSubmitRequest.SelectedAnswer(q1Id, q1CorrectOpt),
                new QuizSubmitRequest.SelectedAnswer(q2Id, q2WrongOpt)
        ));
        mockMvc.perform(post("/api/quizzes/" + quizId + "/submit")
                        .header("Authorization", "Bearer " + enrolledToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(valid)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.score").value(3))
                .andExpect(jsonPath("$.totalMarks").value(8));

        // 6. Duplicate submission rejected with 409 Conflict
        mockMvc.perform(post("/api/quizzes/" + quizId + "/submit")
                        .header("Authorization", "Bearer " + enrolledToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(valid)))
                .andExpect(status().isConflict());
    }

    @Test
    void testAssignmentOwnershipAndGradedSubmissionLock() throws Exception {
        AssignmentRequest req = new AssignmentRequest();
        req.setTitle("Locking Test Assignment");
        req.setDescription("Verify grading locks resubmission");
        req.setDeadline(LocalDateTime.now().plusDays(3));
        req.setMaxMarks(50);

        MvcResult aRes = mockMvc.perform(post("/api/courses/" + courseA.getId() + "/assignments")
                        .header("Authorization", "Bearer " + teacherAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn();
        Long assignmentId = objectMapper.readTree(aRes.getResponse().getContentAsString()).get("id").asLong();

        // Student submits initially
        MvcResult subRes = mockMvc.perform(post("/api/assignments/" + assignmentId + "/submit")
                        .header("Authorization", "Bearer " + enrolledToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AssignmentSubmissionRequest("Initial answer"))))
                .andExpect(status().isOk())
                .andReturn();
        Long subId = objectMapper.readTree(subRes.getResponse().getContentAsString()).get("id").asLong();

        // Unrelated Teacher B cannot view submissions or grade
        mockMvc.perform(get("/api/assignments/" + assignmentId + "/submissions")
                        .header("Authorization", "Bearer " + teacherBToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/assignments/submissions/" + subId + "/grade")
                        .header("Authorization", "Bearer " + teacherBToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new GradeSubmissionRequest(45, "Unauthorized"))))
                .andExpect(status().isForbidden());

        // Teacher A grades submission -> marks validated (reject > maxMarks)
        mockMvc.perform(post("/api/assignments/submissions/" + subId + "/grade")
                        .header("Authorization", "Bearer " + teacherAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new GradeSubmissionRequest(99, "Too high"))))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/assignments/submissions/" + subId + "/grade")
                        .header("Authorization", "Bearer " + teacherAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new GradeSubmissionRequest(46, "Well structured!"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.graded").value(true));

        // Student cannot overwrite an already graded submission
        mockMvc.perform(post("/api/assignments/" + assignmentId + "/submit")
                        .header("Authorization", "Bearer " + enrolledToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AssignmentSubmissionRequest("Tampered answer after grading"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void testCrossAccountNotificationAndSubmissionFileIdorBlocked() throws Exception {
        // 1. Notification ownership isolation
        notificationService.sendNotification(studentEnrolled, "Private Notice", "Only for enrolled student", "NOTICE", "/student/dashboard.html");
        Long notifId = notificationRepository.findByUserIdOrderByCreatedAtDesc(studentEnrolled.getId()).get(0).getId();

        mockMvc.perform(put("/api/notifications/" + notifId + "/read")
                        .header("Authorization", "Bearer " + outsiderToken))
                .andExpect(status().isNotFound());
        assertFalse(notificationRepository.findById(notifId).orElseThrow().isReadStatus(),
                "Outsider must not mark another user's notification read");

        // 2. Assignment submission file download isolation + nosniff header
        AssignmentRequest aReq = new AssignmentRequest();
        aReq.setTitle("Confidential Submission Assignment");
        aReq.setDescription("File ownership check");
        aReq.setDeadline(LocalDateTime.now().plusDays(2));
        aReq.setMaxMarks(20);

        MvcResult aRes = mockMvc.perform(post("/api/courses/" + courseA.getId() + "/assignments")
                        .header("Authorization", "Bearer " + teacherAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(aReq)))
                .andExpect(status().isCreated())
                .andReturn();
        Long assignId = objectMapper.readTree(aRes.getResponse().getContentAsString()).get("id").asLong();

        MockMultipartFile subFile = new MockMultipartFile("file", "my_report.pdf", "application/pdf", "%PDF-1.4 Student report".getBytes());
        MvcResult sRes = mockMvc.perform(multipart("/api/assignments/" + assignId + "/submit-file")
                        .file(subFile)
                        .param("answerText", "Report attached")
                        .header("Authorization", "Bearer " + enrolledToken))
                .andExpect(status().isOk())
                .andReturn();
        Long submissionId = objectMapper.readTree(sRes.getResponse().getContentAsString()).get("id").asLong();

        // Outsider student & unrelated Teacher B blocked
        mockMvc.perform(get("/api/assignments/submissions/" + submissionId + "/file")
                        .header("Authorization", "Bearer " + outsiderToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/assignments/submissions/" + submissionId + "/file")
                        .header("Authorization", "Bearer " + teacherBToken))
                .andExpect(status().isForbidden());

        // Owning student & Teacher A allowed with X-Content-Type-Options: nosniff
        mockMvc.perform(get("/api/assignments/submissions/" + submissionId + "/file")
                        .header("Authorization", "Bearer " + enrolledToken))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));
        mockMvc.perform(get("/api/assignments/submissions/" + submissionId + "/file")
                        .header("Authorization", "Bearer " + teacherAToken))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));
    }

    @Test
    void testQuizScheduleWindowsConcurrentSubmissionAndAssignmentDeadlineEnforcement() throws Exception {
        // 1. Future start time blocks quiz submission
        QuizRequest quizReq = new QuizRequest();
        quizReq.setTitle("Scheduled & Concurrent Quiz");
        quizReq.setStartTime(LocalDateTime.now().plusHours(1));
        quizReq.setEndTime(LocalDateTime.now().plusHours(2));

        MvcResult qRes = mockMvc.perform(post("/api/courses/" + courseA.getId() + "/quizzes")
                        .header("Authorization", "Bearer " + teacherAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(quizReq)))
                .andExpect(status().isCreated())
                .andReturn();
        Long quizId = objectMapper.readTree(qRes.getResponse().getContentAsString()).get("id").asLong();

        QuizQuestionRequest qq = new QuizQuestionRequest();
        qq.setQuestionText("Q1 concurrency check");
        qq.setMarks(5);
        qq.setOptions(List.of(new QuizOptionRequest("Yes", true), new QuizOptionRequest("No", false)));
        MvcResult qqRes = mockMvc.perform(post("/api/quizzes/" + quizId + "/questions")
                        .header("Authorization", "Bearer " + teacherAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(qq)))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode qqJson = objectMapper.readTree(qqRes.getResponse().getContentAsString());
        Long qId = qqJson.get("id").asLong();
        Long optId = qqJson.get("options").get(0).get("id").asLong();

        String submitBody = objectMapper.writeValueAsString(new QuizSubmitRequest(
                List.of(new QuizSubmitRequest.SelectedAnswer(qId, optId))));

        // Before startTime -> 400
        mockMvc.perform(post("/api/quizzes/" + quizId + "/submit")
                        .header("Authorization", "Bearer " + enrolledToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(submitBody))
                .andExpect(status().isBadRequest());

        // Past endTime -> 400
        Quiz quizEntity = quizRepository.findById(quizId).orElseThrow();
        quizEntity.setStartTime(LocalDateTime.now().minusHours(2));
        quizEntity.setEndTime(LocalDateTime.now().minusMinutes(5));
        quizRepository.save(quizEntity);

        mockMvc.perform(post("/api/quizzes/" + quizId + "/submit")
                        .header("Authorization", "Bearer " + enrolledToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(submitBody))
                .andExpect(status().isBadRequest());

        // 2. Open window -> fire 5 simultaneous concurrent submissions -> only 1 persists (200), rest fail (409)
        quizEntity.setEndTime(LocalDateTime.now().plusHours(1));
        quizRepository.save(quizEntity);

        int threads = 5;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch startLatch = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit(() -> {
                startLatch.await();
                return mockMvc.perform(post("/api/quizzes/" + quizId + "/submit")
                                .header("Authorization", "Bearer " + enrolledToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(submitBody))
                        .andReturn().getResponse().getStatus();
            }));
        }
        startLatch.countDown();

        int okCount = 0;
        int conflictCount = 0;
        for (Future<Integer> f : futures) {
            int st = f.get();
            if (st == 200) okCount++;
            else if (st == 409) conflictCount++;
            else fail("Unexpected concurrent quiz submission status: " + st);
        }
        pool.shutdown();

        assertEquals(1, okCount, "Exactly one concurrent quiz attempt must succeed");
        assertEquals(threads - 1, conflictCount, "Duplicate concurrent quiz attempts must receive 409 Conflict");
        assertEquals(1, quizAttemptRepository.findByQuizIdAndStudentId(quizId, studentEnrolled.getId()).size());

        // 3. Past assignment deadline rejects student submission (400 Bad Request)
        AssignmentRequest aReq = new AssignmentRequest();
        aReq.setTitle("Deadline Enforcement Assignment");
        aReq.setDescription("Past due test");
        aReq.setDeadline(LocalDateTime.now().plusDays(1));
        aReq.setMaxMarks(25);

        MvcResult aRes = mockMvc.perform(post("/api/courses/" + courseA.getId() + "/assignments")
                        .header("Authorization", "Bearer " + teacherAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(aReq)))
                .andExpect(status().isCreated())
                .andReturn();
        Long expiredAssignId = objectMapper.readTree(aRes.getResponse().getContentAsString()).get("id").asLong();

        Assignment assignEntity = assignmentRepository.findById(expiredAssignId).orElseThrow();
        assignEntity.setDeadline(LocalDateTime.now().minusMinutes(1));
        assignmentRepository.save(assignEntity);

        mockMvc.perform(post("/api/assignments/" + expiredAssignId + "/submit")
                        .header("Authorization", "Bearer " + enrolledToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AssignmentSubmissionRequest("Late submission"))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void testFileUploadMimeSpoofingDangerousScriptBlockingAndNosniffHeaders() throws Exception {
        // 1. Disallowed extension (.sh) rejected
        MockMultipartFile shellFile = new MockMultipartFile("file", "payload.sh", "application/x-sh", "#!/bin/sh\nid\n".getBytes());
        mockMvc.perform(multipart("/api/courses/" + courseA.getId() + "/materials")
                        .file(shellFile)
                        .param("title", "Disallowed Shell Script")
                        .header("Authorization", "Bearer " + teacherAToken))
                .andExpect(status().isBadRequest());

        // 2. Spoofed HTML MIME type disguised as .pdf rejected
        MockMultipartFile spoofedMime = new MockMultipartFile("file", "fake.pdf", "text/html", "Plain notes".getBytes());
        mockMvc.perform(multipart("/api/courses/" + courseA.getId() + "/materials")
                        .file(spoofedMime)
                        .param("title", "Spoofed MIME Material")
                        .header("Authorization", "Bearer " + teacherAToken))
                .andExpect(status().isBadRequest());

        // 3. Disguised <script> XSS payload inside .pdf MIME rejected
        MockMultipartFile scriptPdf = new MockMultipartFile("file", "xss.pdf", "application/pdf", "<html><script>alert(1)</script></html>".getBytes());
        mockMvc.perform(multipart("/api/faculty/documents")
                        .file(scriptPdf)
                        .param("documentType", "CV")
                        .param("title", "Disguised XSS Payload")
                        .header("Authorization", "Bearer " + teacherAToken))
                .andExpect(status().isBadRequest());

        // 4. Clean PDF succeeds and returns X-Content-Type-Options: nosniff on preview & download
        MockMultipartFile cleanPdf = new MockMultipartFile("file", "clean_lecture.pdf", "application/pdf", "%PDF-1.4 Clean lecture".getBytes());
        MvcResult okRes = mockMvc.perform(multipart("/api/courses/" + courseA.getId() + "/materials")
                        .file(cleanPdf)
                        .param("title", "Clean Lecture PDF")
                        .header("Authorization", "Bearer " + teacherAToken))
                .andExpect(status().isCreated())
                .andReturn();
        Long matId = objectMapper.readTree(okRes.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(get("/api/materials/" + matId + "/preview")
                        .header("Authorization", "Bearer " + enrolledToken))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));

        mockMvc.perform(get("/api/materials/" + matId + "/download")
                        .header("Authorization", "Bearer " + enrolledToken))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));
    }
}
