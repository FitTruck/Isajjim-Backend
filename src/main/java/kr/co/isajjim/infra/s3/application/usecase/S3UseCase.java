package kr.co.isajjim.infra.s3.application.usecase;

import kr.co.isajjim.global.annotation.UseCase;
import kr.co.isajjim.infra.s3.application.dto.PresignedUrlListResponse;
import kr.co.isajjim.infra.s3.application.dto.PresignedUrlRequest;
import kr.co.isajjim.infra.s3.application.mapper.S3Mapper;
import kr.co.isajjim.infra.s3.domain.service.S3Service;
import lombok.RequiredArgsConstructor;

@UseCase
@RequiredArgsConstructor
public class S3UseCase {

    private final S3Service s3Service;

    public PresignedUrlListResponse generatePresignedUrl(PresignedUrlRequest request, Long userId) {
        var urls = request.fileNames().stream()
                .map(name -> s3Service.createKey(name, request.folder(), userId))
                .map(key -> S3Mapper.toPresignedUrlResponse(
                        s3Service.generatePresignedUrl(key), s3Service.generateFileUrl(key), key))
                .toList();
        return S3Mapper.toPresignedUrlListResponse(urls);
    }
}
