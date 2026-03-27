import {Component} from '@angular/core';
import {FormsModule} from '@angular/forms';
import {HttpClient, HttpDownloadProgressEvent, HttpEventType} from '@angular/common/http';
import {MarkdownComponent} from 'ngx-markdown';

@Component({
  selector: 'app-chat',
  imports: [
    FormsModule,
    MarkdownComponent
  ],
  templateUrl: './chat.html',
  styleUrl: './chat.css',
})
export class Chat {
  private readonly baseUrl = 'http://localhost:8080';
  readonly sessionId: string = this.createSessionId();
  question: string = '';
  reponse: string = '';
  progress: boolean = false;
  isListening: boolean = false;
  uploadProgress: boolean = false;
  deleteProgress: boolean = false;
  uploadMessage: string = '';
  selectedPdf: File | null = null;
  private recognition: any | null = null;

  constructor(private http: HttpClient) {
    this.initSpeechRecognition();
  }

  askAgent() {
    if (!this.question.trim()) {
      return;
    }

    this.reponse = '';
    this.progress = true;
    this.http
      .get(
        this.baseUrl +
          '/askAgent?question=' +
          encodeURIComponent(this.question) +
          '&sessionId=' +
          encodeURIComponent(this.sessionId),
        {
        responseType: 'text',
        observe: 'events',
        reportProgress: true
        }
      )
      .subscribe({
        next: resp => {
          if (resp.type === HttpEventType.DownloadProgress) {
            this.reponse = (resp as HttpDownloadProgressEvent).partialText ?? '';
          }
        },
        error: err => {
          console.log(err);
        },
        complete: () => {
          this.progress = false;
          this.speakResponse();
        }
      });
  }

  onPdfSelected(event: Event) {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0] ?? null;
    if (file && file.type === 'application/pdf') {
      this.selectedPdf = file;
      this.uploadMessage = 'PDF selectionne: ' + file.name;
      return;
    }
    this.selectedPdf = null;
    this.uploadMessage = 'Choisissez un fichier PDF valide.';
  }

  uploadPdf() {
    if (!this.selectedPdf) {
      this.uploadMessage = 'Aucun PDF selectionne.';
      return;
    }

    const formData = new FormData();
    formData.append('file', this.selectedPdf);
    formData.append('sessionId', this.sessionId);
    this.uploadProgress = true;
    this.uploadMessage = '';

    this.http.post<any>(this.baseUrl + '/uploadPdf', formData).subscribe({
      next: resp => {
        this.uploadMessage = `PDF charge (${resp.chunks} extraits): ${resp.filename}`;
      },
      error: err => {
        console.log(err);
        this.uploadMessage = 'Echec de chargement du PDF.';
      },
      complete: () => {
        this.uploadProgress = false;
      }
    });
  }

  removePdf() {
    this.deleteProgress = true;
    this.http
      .delete<any>(this.baseUrl + '/pdf?sessionId=' + encodeURIComponent(this.sessionId))
      .subscribe({
        next: resp => {
          this.uploadMessage = resp.message ?? 'PDF supprime.';
          this.selectedPdf = null;
        },
        error: err => {
          console.log(err);
          this.uploadMessage = 'Echec de suppression du PDF.';
        },
        complete: () => {
          this.deleteProgress = false;
        }
      });
  }

  startListening() {
    if (!this.recognition) {
      return;
    }
    this.question = '';
    this.isListening = true;
    this.recognition.start();
  }

  stopListening() {
    if (!this.recognition) {
      return;
    }
    this.recognition.stop();
    this.isListening = false;
  }

  stopSpeaking() {
    window.speechSynthesis.cancel();
  }

  private initSpeechRecognition() {
    const win = window as any;
    const SpeechRecognition = win.SpeechRecognition || win.webkitSpeechRecognition;
    if (!SpeechRecognition) {
      return;
    }

    this.recognition = new SpeechRecognition();
    this.recognition.lang = 'fr-FR';
    this.recognition.interimResults = true;
    this.recognition.continuous = false;

    this.recognition.onresult = (event: any) => {
      let transcript = '';
      for (let i = 0; i < event.results.length; i++) {
        transcript += event.results[i][0].transcript;
      }
      this.question = transcript.trim();
    };

    this.recognition.onend = () => {
      this.isListening = false;
    };
  }

  private speakResponse() {
    if (!this.reponse?.trim()) {
      return;
    }

    window.speechSynthesis.cancel();
    const utterance = new SpeechSynthesisUtterance(this.reponse);
    utterance.lang = 'fr-FR';
    utterance.rate = 1;
    utterance.pitch = 1;
    window.speechSynthesis.speak(utterance);
  }

  private createSessionId(): string {
    return 'sess-' + crypto.randomUUID();
  }
}
