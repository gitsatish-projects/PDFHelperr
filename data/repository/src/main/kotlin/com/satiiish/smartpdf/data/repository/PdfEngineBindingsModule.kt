package com.satiiish.smartpdf.data.repository

import com.satiiish.smartpdf.pdfengine.annotation.PdfAnnotationEngine
import com.satiiish.smartpdf.pdfengine.annotation.PdfBoxAnnotationEngine
import com.satiiish.smartpdf.pdfengine.manipulation.PdfBoxManipulationEngine
import com.satiiish.smartpdf.pdfengine.manipulation.PdfManipulationEngine
import com.satiiish.smartpdf.pdfengine.security.PdfBoxSecurityEngine
import com.satiiish.smartpdf.pdfengine.security.PdfSecurityEngine
import com.satiiish.smartpdf.pdfengine.viewer.HybridPdfViewerEngine
import com.satiiish.smartpdf.pdfengine.viewer.PdfViewerEngine
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class PdfEngineBindingsModule {
    @Binds abstract fun bindViewerEngine(impl: HybridPdfViewerEngine): PdfViewerEngine
    @Binds abstract fun bindManipulationEngine(impl: PdfBoxManipulationEngine): PdfManipulationEngine
    @Binds abstract fun bindAnnotationEngine(impl: PdfBoxAnnotationEngine): PdfAnnotationEngine
    @Binds abstract fun bindSecurityEngine(impl: PdfBoxSecurityEngine): PdfSecurityEngine
}
