package BITAmin.BE.project.controller;

import BITAmin.BE.global.dto.ApiResponse;
import BITAmin.BE.project.dto.ProjectDetail;
import BITAmin.BE.project.dto.ProjectInfoDto;
import BITAmin.BE.project.dto.ProjectPpt;
import BITAmin.BE.project.dto.ProjectThumbnail;
import BITAmin.BE.project.dto.UploadCompleteRequest;
import BITAmin.BE.project.dto.UploadUrlRequest;
import BITAmin.BE.project.dto.UploadUrlResponse;
import BITAmin.BE.project.service.DirectUploadService;
import BITAmin.BE.project.service.ProjectFileUploadService;
import BITAmin.BE.project.service.ProjectService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/project")
public class ProjectController {

    private final ProjectService projectService;
    private final ProjectFileUploadService projectFileUploadService;
    private final DirectUploadService directUploadService;

    /** 서버 경유 업로드(이전 방식). 새 업로드는 /upload-url → /upload-complete 사용 */
    @PostMapping("/upload")
    public ResponseEntity<String> uploadFile(
            @RequestParam("file") MultipartFile file,
            @RequestParam("type") String type,
            @RequestParam("projectId") Long projectId
    ) {
        return ResponseEntity.ok(projectFileUploadService.upload(file, type, projectId));
    }

    /** 브라우저가 S3에 직접 올릴 수 있는 업로드 주소를 발급합니다. 파일은 서버를 거치지 않습니다. */
    @PostMapping("/upload-url")
    public ResponseEntity<ApiResponse<UploadUrlResponse>> createUploadUrl(@RequestBody UploadUrlRequest request) {
        UploadUrlResponse response = directUploadService.createUploadUrl(request);
        return ResponseEntity.ok(ApiResponse.success("업로드 주소 발급 성공", response));
    }

    /** 직접 업로드가 끝난 파일을 프로젝트에 연결합니다. 큰 PDF는 연결 후 뒤에서 압축합니다. */
    @PostMapping("/upload-complete")
    public ResponseEntity<ApiResponse<String>> completeUpload(@RequestBody UploadCompleteRequest request) {
        String url = directUploadService.completeUpload(request);
        return ResponseEntity.ok(ApiResponse.success("업로드 완료", url));
    }


    /**
     * projectId로 삭제합니다. projectTitle은 이전 프론트 호환용이며, 제목이 겹치면 엉뚱한 프로젝트를 지울 수 있어 projectId를 우선합니다.
     * (이전 코드는 "ppt/{제목}/" 폴더를 지웠지만 실제 키는 "ppt/{UUID}-파일명"이라 파일이 지워지지 않았음)
     */
    @DeleteMapping
    public ResponseEntity<String> deleteProject(
            @RequestParam(required = false) Long projectId,
            @RequestParam(required = false) String projectTitle) {
        projectService.deleteProjectWithFiles(projectService.resolveProjectId(projectId, projectTitle));
        return ResponseEntity.ok("프로젝트 및 연관 파일 삭제 완료");
    }

    @PostMapping("/uploadInfo")
    public ResponseEntity<ApiResponse<ProjectInfoDto>> uploadFileInfo(@RequestBody ProjectInfoDto dto){
        ProjectInfoDto response = projectService.uploadFileInfo(dto);
        return ResponseEntity.ok(ApiResponse.success("프로젝트 업로드 성공", response));
    }

    @PutMapping("/{projectId}")
    public ResponseEntity<ApiResponse<ProjectInfoDto>> updateProject(
            @PathVariable Long projectId,
            @RequestBody ProjectInfoDto dto) {

        ProjectInfoDto response = projectService.updateProject(projectId, dto);
        return ResponseEntity.ok(ApiResponse.success("프로젝트 수정 성공", response));
    }
    @GetMapping("/all")
    public ResponseEntity<ApiResponse<List<ProjectThumbnail>>> getAllProjects() {
        List<ProjectThumbnail> projects = projectService.getAllProjects();
        return ResponseEntity.ok(ApiResponse.success("프로젝트 전체 조회 성공", projects));
    }
    @GetMapping
    public ResponseEntity<ApiResponse<ProjectDetail>> getCertainProjects(
            @RequestParam Long projectId
    ){
        ProjectDetail project=projectService.getCertainProject(projectId);
        return ResponseEntity.ok(ApiResponse.success("프로젝트 조회 성공", project));
    }
    @GetMapping("/ppt/{projectId}")
    public ResponseEntity<ApiResponse<ProjectPpt>> getProjectPpt(
            @PathVariable Long projectId
    ){
        ProjectPpt ppt = projectService.getProjectPpt(projectId);
        return ResponseEntity.ok(ApiResponse.success("프로젝트 ppt 반환성공", ppt));

    }
}
