package com.example.Matcho.media;

import org.springframework.data.jpa.repository.JpaRepository;

interface MediaStore extends JpaRepository<MediaAsset,String> {}
