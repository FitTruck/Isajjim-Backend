package kr.co.isajjim.domains.image.domain.service;

import kr.co.isajjim.domains.image.persistence.entity.Image;
import kr.co.isajjim.domains.image.persistence.repository.ImageRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class ImageService {

    private final ImageRepository imageRepository;

    public List<Image> getAllByEstimateId(Long estimateId) {
        return imageRepository.findAllByEstimateId(estimateId);
    }
}
